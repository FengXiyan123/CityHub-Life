"""CityHub-Life 重构版 | FengXiyan
仅在本机临时目录中创建 MySQL 双库、Redis、Kafka 和两份应用。
"""
import argparse
import json
import os
import re
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import time
from contextlib import ExitStack, contextmanager
from pathlib import Path
from urllib.request import urlopen

TESTS = Path(__file__).resolve().parent
ROOT = TESTS.parent
CORE = ROOT / "cityhub-core-service"
JAVA = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if os.getenv("JAVA_HOME") else "java"
PORTS = (43316, 46380, 49392, 49393, 48101, 48102, 48201, 48202)


def prepare(work, offline):
    for executable in ("mvn", JAVA, "mysqld", "mysql", "redis-server", "redis-cli", "node"):
        if not shutil.which(executable):
            raise RuntimeError(f"找不到 {executable}，请检查环境")
    for port in PORTS:
        with socket.socket() as probe:
            probe.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            probe.bind(("127.0.0.1", port))

    jars = [jar for jar in (CORE / "target").glob("cityhub-core-service-*.jar")
            if not jar.name.endswith(("-sources.jar", "-javadoc.jar", "-tests.jar"))]
    if len(jars) != 1:
        raise RuntimeError("请先在项目根目录打包，确保只有一个可执行核心服务 JAR")

    # 配置只生成在临时目录；不继承开发库地址和口令。
    resources = CORE / "src/main/resources"
    app = (resources / "application.yml").read_text(encoding="utf-8")
    shard = (resources / "shardingsphere.yaml").read_text(encoding="utf-8")
    app = re.sub(r"(?m)^ +password:.*\n", "", app)
    app = app.replace("port: 6379", "port: 46380").replace(
        "classpath:shardingsphere.yaml", f"absolutepath:{work}/shard.yaml")
    app = re.sub(r"bootstrap-servers:.*", "bootstrap-servers: 127.0.0.1:49392", app)
    shard = re.sub(r"(?m)^    password:.*", '    password: ""', shard)
    shard = re.sub(r"jdbc:mysql://[^/]+/", "jdbc:mysql://127.0.0.1:43316/", shard)
    if (shard.count("127.0.0.1:43316/") != 2 or "46380" not in app or
            "49392" not in app or f"absolutepath:{work}/shard.yaml" not in app):
        raise RuntimeError("项目配置结构已变化，无法生成隔离环境")
    (work / "app.yml").write_text(app, encoding="utf-8")
    (work / "shard.yaml").write_text(shard, encoding="utf-8")
    (work / "kafka.properties").write_text(f"""process.roles=broker,controller
node.id=1
controller.quorum.voters=1@127.0.0.1:49393
listeners=PLAINTEXT://127.0.0.1:49392,CONTROLLER://127.0.0.1:49393
advertised.listeners=PLAINTEXT://127.0.0.1:49392
controller.listener.names=CONTROLLER
listener.security.protocol.map=CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT
inter.broker.listener.name=PLAINTEXT
log.dirs={work}/kafka
num.partitions=1
offsets.topic.replication.factor=1
transaction.state.log.replication.factor=1
transaction.state.log.min.isr=1
group.initial.rebalance.delay.ms=0
""", encoding="utf-8")
    shutil.copyfile(TESTS / "kafka-pom.xml", work / "pom.xml")
    subprocess.run(["mvn", *(["-o"] if offline else []), "-q",
                    "org.apache.maven.plugins:maven-dependency-plugin:3.10.0:build-classpath",
                    "-Dmdep.outputFile=cp"], cwd=work, check=True, stdout=sys.stderr)
    return jars[0]


@contextmanager
def service(work, name, command):
    with (work / f"{name}.log").open("wb") as log:
        child = subprocess.Popen(command, cwd=work, stdout=log, stderr=subprocess.STDOUT,
                                 start_new_session=True)
        try:
            yield child
        finally:
            if child.poll() is None:
                child.terminate()
                try:
                    child.wait(25)
                except subprocess.TimeoutExpired:
                    child.kill()
                    child.wait()


def wait_ready(child, port, health=False):
    for _ in range(240):
        if child.poll() is not None:
            raise RuntimeError(f"端口 {port} 对应服务提前退出")
        try:
            if health:
                with urlopen(f"http://127.0.0.1:{port}/actuator/health", timeout=2) as response:
                    if json.load(response)["status"] == "UP":
                        return
            else:
                with socket.create_connection(("127.0.0.1", port), timeout=1):
                    return
        except OSError:
            pass
        time.sleep(0.5)
    raise RuntimeError(f"等待本机端口 {port} 超时")


def middleware(work, stack):
    db = work / "db"
    sock = work / "my.sock"
    subprocess.run(["mysqld", "--no-defaults", "--initialize-insecure", f"--datadir={db}",
                    f"--log-error={work}/init.log"], cwd=work, check=True)
    mysql = stack.enter_context(service(work, "mysql", [
        "mysqld", "--no-defaults", f"--datadir={db}", f"--socket={sock}",
        "--port=43316", "--bind-address=127.0.0.1", "--mysqlx=0", "--secure-file-priv=NULL",
        "--skip-log-bin", f"--pid-file={work}/mysql.pid"]))
    wait_ready(mysql, 43316)
    client = ["mysql", "--no-defaults", "-uroot", "-S", str(sock)]
    path = subprocess.check_output([*client, "-NBe", "select @@datadir"], text=True)
    if Path(path.strip()).resolve() != db:
        raise RuntimeError("临时 MySQL 数据目录不符，已阻止导入")
    for filename in ("1_create_database.sql", "cityhub_0.sql", "cityhub_1.sql"):
        with (ROOT / "sql" / filename).open("rb") as source:
            subprocess.run(client, stdin=source, check=True)

    redis = stack.enter_context(service(work, "redis", [
        "redis-server", "--bind", "127.0.0.1", "--port", "46380", "--save", "",
        "--appendonly", "no", "--dir", str(work)]))
    wait_ready(redis, 46380)
    kafka = [JAVA, "-Xmx512m", "-cp", (work / "cp").read_text().strip()]
    storage = [*kafka, "kafka.tools.StorageTool"]
    cluster = subprocess.check_output([*storage, "random-uuid"], cwd=work, text=True).strip()
    subprocess.run([*storage, "format", "-t", cluster, "-c", "kafka.properties"],
                   cwd=work, check=True, stdout=sys.stderr)
    broker = stack.enter_context(service(work, "broker", [*kafka, "kafka.Kafka", "kafka.properties"]))
    wait_ready(broker, 49392)


def applications(work, stack, jar, limits):
    apps = []
    for i in (1, 2):
        args = [JAVA, "-Xms256m", "-Xmx768m", "-Duser.timezone=Asia/Shanghai", "-jar", str(jar),
                f"--spring.config.location=file:{work}/app.yml", "--server.address=127.0.0.1",
                f"--server.port={48100+i}", f"--management.server.port={48200+i}",
                "--cityhub.admin.user-ids=1987042234935279617", f"--cityhub.upload.blog-dir={work}/blogs",
                "--seckill.reconciliation.order-age-seconds=1",
                "--seckill.reconciliation.interval-ms=3600000", "--seckill.pending-scan-ms=1500",
                "--spring.kafka.consumer.properties.session.timeout.ms=12000",
                "--spring.kafka.consumer.properties.heartbeat.interval.ms=2000"]
        if limits:
            args.append(f"--rate-limit.enable-sliding-window={str(i == 2).lower()}")
        else:
            args.extend(["--rate-limit.ip-max-attempts=100000", "--rate-limit.user-max-attempts=5000"])
        apps.append(stack.enter_context(service(work, f"app{i}", args)))
    for i, child in enumerate(apps, 1):
        wait_ready(child, 48200 + i, health=True)
    for _ in range(120):
        if any("partitions assigned: [cityhub-seckill_voucher_topic-0]" in log.read_text(errors="replace")
               for log in work.glob("app*.log")):
            return
        time.sleep(0.5)
    raise RuntimeError("订单分区未就绪")


def run(work, args):
    jar = prepare(work, args.offline)
    with ExitStack() as stack:
        middleware(work, stack)
        applications(work, stack, jar, args.mode == "limits")
        env = dict(os.environ, CITYHUB_QA="isolated", CITYHUB_LAB=str(work))
        print(f"隔离服务已就绪，目录：{work}", flush=True, file=sys.stderr)
        if args.samples:
            stream = stack.enter_context(args.samples.open("x", encoding="utf-8"))
            sampler = subprocess.Popen(["node", TESTS / "monitor.cjs"], cwd=work, env=env,
                                       stdout=stream, start_new_session=True)
            stack.callback(stop_sampler, sampler)
        if args.mode == "serve":
            print("按 Ctrl+C 关闭隔离环境", flush=True, file=sys.stderr)
            while True:
                time.sleep(1)
        if args.mode == "smoke":
            subprocess.run(["node", TESTS / "hot.cjs", "smoke"], env=env, cwd=work, check=True)
        if args.mode in ("steps", "soak", "rate"):
            subprocess.run(["node", TESTS / "hot.cjs", args.mode], env=env, cwd=work, check=True)
            return
        with (TESTS / f"{args.mode}.txt").open() as plan:
            subprocess.run(["node", TESTS / "sale.cjs"], env=env, cwd=work, stdin=plan, check=True)
        subprocess.run(["node", TESTS / "verify.cjs"], env=env, cwd=work, check=True)


def stop_sampler(child):
    if child.poll() is None:
        child.terminate()
        child.wait()
    if child.returncode not in (0, -signal.SIGTERM):
        raise RuntimeError("采样进程异常退出，请检查采样文件")


def stop(*_):
    raise KeyboardInterrupt


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=["smoke", "sale", "limits", "serve", "steps", "soak", "rate"])
    parser.add_argument("--samples", type=Path, help="资源采样输出路径，文件必须不存在")
    parser.add_argument("--offline", action="store_true", help="使用 Maven 已缓存的 Kafka 依赖")
    args = parser.parse_args()
    if args.samples:
        args.samples = args.samples.resolve()
        args.samples.parent.mkdir(parents=True, exist_ok=True)
        if args.samples.exists():
            parser.error("采样文件已存在，请指定新路径")
    signal.signal(signal.SIGTERM, stop)
    with tempfile.TemporaryDirectory(prefix="cityhub-qa-", dir="/tmp") as temp:
        try:
            run(Path(temp).resolve(), args)
        except KeyboardInterrupt:
            print("已关闭本次临时服务。")
            raise SystemExit(130)
