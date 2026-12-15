package com.cityhub.controller;

import com.cityhub.dto.Result;
import com.cityhub.service.BlogImageService;
import com.cityhub.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import static com.cityhub.utils.SystemConstants.BLOG_IMAGE_PATH;

/**
 * @program:CityHub-Life重构版
 * @description: 探店图片上传、预览和草稿清理
 * @author:FengXiyan
 */
@RestController
@RequiredArgsConstructor
public class UploadController {
    private final BlogImageService images;

    @PostMapping("/upload/blog")
    public Result<String> uploadImage(@RequestParam("file") MultipartFile file) {
        return Result.ok(images.upload(UserHolder.getUser().getId(), file));
    }

    @DeleteMapping("/upload/blog/delete")
    public Result<Void> deleteBlogImg(@RequestParam("name") String name) {
        images.delete(UserHolder.getUser().getId(), name);
        return Result.ok();
    }

    @GetMapping(BLOG_IMAGE_PATH + "{userId}/{filename}")
    public ResponseEntity<Resource> image(@PathVariable("userId") Long userId,
                                          @PathVariable("filename") String filename) {
        Resource image = images.find(userId, filename);
        if (image == null) {
            return ResponseEntity.notFound().build();
        }
        MediaType type = filename.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type).body(image);
    }
}
