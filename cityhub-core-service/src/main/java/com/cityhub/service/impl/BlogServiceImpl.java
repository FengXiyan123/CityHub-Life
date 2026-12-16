package com.cityhub.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.dto.Result;
import com.cityhub.dto.ScrollResult;
import com.cityhub.dto.UserDTO;
import com.cityhub.entity.Blog;
import com.cityhub.entity.Follow;
import com.cityhub.entity.User;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.BlogMapper;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.service.BlogImageService;
import com.cityhub.service.IBlogService;
import com.cityhub.service.IFollowService;
import com.cityhub.service.IShopService;
import com.cityhub.service.IUserService;
import com.cityhub.toolkit.SnowflakeIdGenerator;
import com.cityhub.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.cityhub.redis.RedisKeyBuild.createRedisKey;
import static com.cityhub.redis.RedisKeyManage.BLOG_LIKED_KEY;
import static com.cityhub.redis.RedisKeyManage.BLOG_LIKE_BASE_KEY;
import static com.cityhub.redis.RedisKeyManage.FEED_KEY;
import static com.cityhub.utils.SystemConstants.MAX_PAGE_SIZE;

/**
 * @program:CityHub-Life重构版
 * @description: 博客接口实现
 * @author:FengXiyan
 **/
@Service
@Slf4j
@RequiredArgsConstructor
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {
    private static final int FEED_PAGE_SIZE = 2;
    private final SnowflakeIdGenerator idGenerator;
    private final IFollowService followService;
    private final IUserService userService;
    private final IShopService shopService;
    private final BlogImageService images;
    private final RedisCache redis;
    private final ServiceLockTool locks;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Long> saveBlog(Blog blog) {
        if (blog.getTitle() == null || blog.getTitle().isBlank() || blog.getTitle().length() > 255) {
            return Result.fail("请输入 1 至 255 个字符的标题");
        }
        if (blog.getContent() == null || blog.getContent().isBlank() || blog.getContent().length() > 2048) {
            return Result.fail("请输入 1 至 2048 个字符的正文");
        }
        if (blog.getImages() == null || blog.getImages().isBlank() || blog.getImages().length() > 2048) {
            return Result.fail("请上传 1 至 9 张图片");
        }
        if (blog.getShopId() == null || blog.getShopId() <= 0 || shopService.getById(blog.getShopId()) == null) {
            return Result.fail("请选择有效的关联商铺");
        }
        Long userId = UserHolder.getUser().getId();
        images.checkForPublish(userId, blog.getImages());

        // 只采纳可编辑字段，作者、主键、点赞和评论计数由服务端决定。
        Blog note = new Blog().setId(idGenerator.nextId()).setUserId(userId).setShopId(blog.getShopId())
                .setTitle(blog.getTitle().strip()).setContent(blog.getContent().strip())
                .setImages(blog.getImages()).setLiked(0).setComments(0);
        if (!save(note)) {
            throw new CityHubFrameException("发布笔记失败");
        }
        List<Follow> fans = followService.lambdaQuery().select(Follow::getUserId)
                .eq(Follow::getFollowUserId, userId).list();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                // 只投递已提交的笔记，取关后保留此前已收到的动态。
                long publishedAt = System.currentTimeMillis();
                for (Follow fan : fans) {
                    try {
                        redis.addForZSet(createRedisKey(FEED_KEY, fan.getUserId()), note.getId().toString(), publishedAt);
                    } catch (RuntimeException ex) {
                        log.error("关注动态投递失败 blogId={} userId={}", note.getId(), fan.getUserId(), ex);
                    }
                }
            }
        });
        return Result.ok(note.getId());
    }

    @Override
    public Result<List<Blog>> queryHotBlog(Integer current) {
        if (current == null || current < 1) {
            return Result.fail("页码必须大于 0");
        }
        List<Blog> records = lambdaQuery().orderByDesc(Blog::getLiked, Blog::getCreateTime, Blog::getId)
                .page(new Page<>(current, MAX_PAGE_SIZE, false)).getRecords();
        fillBlogDetails(records);
        return Result.ok(records);
    }

    @Override
    public Result<List<Blog>> queryBlogByUserId(Long userId, Integer current) {
        if (userId == null || userId <= 0 || current == null || current < 1) {
            return Result.fail("用户 ID 或页码无效");
        }
        List<Blog> records = lambdaQuery().eq(Blog::getUserId, userId)
                .orderByDesc(Blog::getCreateTime, Blog::getId)
                .page(new Page<>(current, MAX_PAGE_SIZE, false)).getRecords();
        fillBlogDetails(records);
        return Result.ok(records);
    }

    @Override
    public Result<Blog> queryBlogById(Long id) {
        Blog blog = getById(id);
        if (blog == null) {
            return Result.fail("笔记不存在");
        }
        fillBlogDetails(List.of(blog));
        return Result.ok(blog);
    }

    private void fillBlogDetails(List<Blog> records) {
        if (records.isEmpty()) {
            return;
        }
        Map<Long, User> authors = queryUsers(records.stream().map(Blog::getUserId).distinct().toList());
        UserDTO viewer = UserHolder.getUser();
        List<Boolean> liked = viewer == null ? List.of() : redis.membershipForZSets(
                records.stream().map(blog -> createRedisKey(BLOG_LIKED_KEY, blog.getId())).toList(),
                viewer.getId().toString());
        for (int i = 0; i < records.size(); i++) {
            Blog blog = records.get(i);
            User author = authors.get(blog.getUserId());
            if (author != null) {
                blog.setName(author.getNickName()).setIcon(author.getIcon());
            }
            blog.setIsLike(viewer != null && liked.get(i));
        }
    }

    private Map<Long, User> queryUsers(List<Long> ids) {
        return userService.lambdaQuery().select(User::getId, User::getNickName, User::getIcon)
                .in(User::getId, ids).list().stream().collect(Collectors.toMap(User::getId, Function.identity()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> likeBlog(Long id) {
        // 同一笔记的切换操作串行到事务完成，避免并发读取同一旧状态。
        locks.lockForTransaction(locks.getLock(LockType.Reentrant, "lock:blog:like", id));
        Blog blog = getById(id);
        if (blog == null) {
            return Result.fail("笔记不存在");
        }
        RedisKeyBuild key = createRedisKey(BLOG_LIKED_KEY, id);
        String member = UserHolder.getUser().getId().toString();
        long base = historicalLikes(blog, key);
        Double previous = redis.scoreForZSet(key, member);
        restoreOnRollback(key, member, previous);
        if (previous == null) {
            redis.addForZSet(key, member, System.currentTimeMillis());
        } else {
            redis.removeForZSet(key, member);
        }
        // 写绝对值而不是累加。上一次计数写入中断时，下次切换可以重新对齐。
        int count = Math.toIntExact(base + redis.sizeForZSet(key));
        if (!Objects.equals(blog.getLiked(), count)
                && !lambdaUpdate().eq(Blog::getId, id).set(Blog::getLiked, count).update()) {
            throw new CityHubFrameException("更新点赞数失败");
        }
        return Result.ok();
    }

    private long historicalLikes(Blog blog, RedisKeyBuild key) {
        // 初始 SQL 只有历史赞总数，没有点赞人。首次操作时保留差额，不虚构排行榜成员。
        RedisKeyBuild baseKey = createRedisKey(BLOG_LIKE_BASE_KEY, blog.getId());
        Long saved = redis.get(baseKey, Long.class);
        if (saved != null) {
            return saved;
        }
        long base = Math.max(0, Objects.requireNonNullElse(blog.getLiked(), 0) - redis.sizeForZSet(key));
        redis.set(baseKey, base);
        return base;
    }

    private void restoreOnRollback(RedisKeyBuild key, String member, Double previous) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public int getOrder() {
                // 在 ServiceLockTool 释放锁之前恢复原有的点赞时间和排名。
                return Integer.MAX_VALUE - 1;
            }

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    if (previous == null) {
                        redis.removeForZSet(key, member);
                    } else {
                        redis.addForZSet(key, member, previous);
                    }
                }
            }
        });
    }

    @Override
    public Result<List<UserDTO>> queryBlogLikes(Long id) {
        if (getById(id) == null) {
            return Result.fail("笔记不存在");
        }
        Set<String> first = redis.rangeForZSet(createRedisKey(BLOG_LIKED_KEY, id), 0, 4);
        if (first.isEmpty()) {
            return Result.ok(List.of());
        }
        // 分片查询不保证 IN 的返回顺序，按点赞时间重新组装最早五位用户。
        List<Long> ids = first.stream().map(Long::valueOf).toList();
        Map<Long, User> users = queryUsers(ids);
        return Result.ok(ids.stream().map(users::get).filter(Objects::nonNull)
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class)).toList());
    }

    @Override
    public Result<ScrollResult> queryBlogOfFollow(Long max, Integer offset) {
        if (max == null || max < 0 || offset == null || offset < 0) {
            return Result.fail("动态游标或偏移量无效");
        }
        RedisKeyBuild key = createRedisKey(FEED_KEY, UserHolder.getUser().getId());
        var tuples = redis.reverseRangeByScoreWithScores(key, 0, max, offset, FEED_PAGE_SIZE);
        ScrollResult result = new ScrollResult();
        result.setList(List.of());
        result.setMinTime(0L);
        result.setOffset(0);
        if (tuples.isEmpty()) {
            return Result.ok(result);
        }

        long minTime = max;
        int skipped = offset;
        List<Long> ids = new ArrayList<>(tuples.size());
        for (var tuple : tuples) {
            ids.add(Long.valueOf(tuple.getValue()));
            long time = tuple.getScore().longValue();
            // 同一毫秒可能横跨多页；只有时间戳变化时才重置已读条数。
            skipped = time == minTime ? skipped + 1 : 1;
            minTime = time;
        }
        Map<Long, Blog> notes = listByIds(ids).stream().collect(Collectors.toMap(Blog::getId, Function.identity()));
        List<Blog> ordered = ids.stream().map(notes::get).filter(Objects::nonNull).toList();
        fillBlogDetails(ordered);
        result.setList(ordered);
        result.setMinTime(minTime);
        result.setOffset(skipped);
        return Result.ok(result);
    }
}
