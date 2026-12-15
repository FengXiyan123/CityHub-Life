package com.cityhub.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cityhub.entity.Blog;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.BlogMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import java.util.regex.Pattern;

import static com.cityhub.utils.SystemConstants.BLOG_IMAGE_PATH;

/**
 * @program:CityHub-Life重构版
 * @description: 本地笔记图片存储。上传、发布和删除共用同一套文件标识。
 * @author:FengXiyan
 */
@Service
public class BlogImageService {
    private static final Pattern FILE_NAME = Pattern.compile("[a-f0-9]{32}\\.(jpg|png)");
    private static final String IMAGE_LOCK = "lock:blog:images";
    private final Path root;
    private final BlogMapper blogs;
    private final ServiceLockTool locks;

    public BlogImageService(@Value("${cityhub.upload.blog-dir}") String directory,
                            BlogMapper blogs, ServiceLockTool locks) {
        this.root = Path.of(directory).toAbsolutePath().normalize();
        this.blogs = blogs;
        this.locks = locks;
    }

    public String upload(long userId, MultipartFile file) {
        if (file.isEmpty()) {
            throw new CityHubFrameException("图片不能为空");
        }
        String filename = UUID.randomUUID().toString().replace("-", "") + imageSuffix(file);
        Path directory = userDirectory(userId);
        try {
            Files.createDirectories(directory);
            Path temp = Files.createTempFile(directory, "upload-", ".tmp");
            try {
                file.transferTo(temp);
                Files.move(temp, directory.resolve(filename));
            } finally {
                Files.deleteIfExists(temp);
            }
            return BLOG_IMAGE_PATH + userId + "/" + filename;
        } catch (IOException ex) {
            throw new CityHubFrameException("图片保存失败，请检查图片存储目录", ex);
        }
    }

    private String imageSuffix(MultipartFile file) {
        // 根据实际内容识别格式，解码前先限制像素数，避免小文件解压后占用过多内存。
        try (InputStream stream = file.getInputStream();
             var input = new MemoryCacheImageInputStream(stream)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new CityHubFrameException("请上传有效的 JPEG 或 PNG 图片");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String suffix = switch (reader.getFormatName().toLowerCase(java.util.Locale.ROOT)) {
                    case "jpeg", "jpg" -> ".jpg";
                    case "png" -> ".png";
                    default -> throw new CityHubFrameException("仅支持 JPEG 或 PNG 图片");
                };
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 20_000_000) {
                    throw new CityHubFrameException("图片不能超过 2000 万像素");
                }
                reader.read(0).flush();
                return suffix;
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw new CityHubFrameException("图片损坏或格式不正确", ex);
        }
    }

    public Resource find(long userId, String filename) {
        if (!FILE_NAME.matcher(filename).matches()) {
            return null;
        }
        Path file = userDirectory(userId).resolve(filename);
        return Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) ? new FileSystemResource(file) : null;
    }

    public void checkForPublish(long userId, String images) {
        String[] names = images.split(",", -1);
        if (names.length > 9 || Arrays.stream(names).distinct().count() != names.length) {
            throw new CityHubFrameException("请上传 1 至 9 张不重复的图片");
        }
        // 删除操作必须等笔记事务提交后再检查引用，避免刚发布的图片被当成草稿删除。
        locks.lockForTransaction(locks.getLock(LockType.Reentrant, IMAGE_LOCK, userId));
        for (String name : names) {
            Path file = ownedFile(userId, name);
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                throw new CityHubFrameException("图片不存在，请重新上传");
            }
        }
    }

    public void delete(long userId, String name) {
        Path file = ownedFile(userId, name);
        var lock = locks.getLock(LockType.Reentrant, IMAGE_LOCK, userId);
        locks.acquire(lock);
        try {
            if (blogs.exists(Wrappers.<Blog>lambdaQuery().apply("FIND_IN_SET({0}, images) > 0", name))) {
                throw new CityHubFrameException("已发布的笔记正在使用该图片");
            }
            // 已清理的草稿重复删除也视为成功。
            if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                Files.deleteIfExists(file);
            }
        } catch (IOException ex) {
            throw new CityHubFrameException("删除图片失败，请稍后重试", ex);
        } finally {
            lock.unlock();
        }
    }

    private Path ownedFile(long userId, String name) {
        String prefix = BLOG_IMAGE_PATH + userId + "/";
        if (!name.startsWith(prefix) || !FILE_NAME.matcher(name.substring(prefix.length())).matches()) {
            throw new CityHubFrameException("仅可操作本人上传的笔记图片");
        }
        return userDirectory(userId).resolve(name.substring(prefix.length()));
    }

    private Path userDirectory(long userId) {
        Path directory = root.resolve(Long.toString(userId));
        if (Files.isSymbolicLink(directory)) {
            throw new CityHubFrameException("图片目录无效");
        }
        return directory;
    }
}
