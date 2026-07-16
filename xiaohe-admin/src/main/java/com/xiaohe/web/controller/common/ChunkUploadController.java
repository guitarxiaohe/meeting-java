package com.xiaohe.web.controller.common;

import com.xiaohe.cms.fileInfo.domain.SysFileInfo;
import com.xiaohe.cms.fileInfo.service.ISysFileInfoService;
import com.xiaohe.common.config.XiaoHeConfig;
import com.xiaohe.common.core.domain.AjaxResult;
import com.xiaohe.common.utils.file.MimeTypeUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.file.*;
import java.text.DecimalFormat;
import java.util.Arrays;
import java.util.UUID;

import static com.xiaohe.common.utils.SecurityUtils.getUsername;

/**
 * 分片上传控制器
 * <p>
 * 大文件（>20MB）分片上传：前端切片 → 逐片上传 → 合并
 */
@RestController
public class ChunkUploadController {

    private static final Logger log = LoggerFactory.getLogger(ChunkUploadController.class);

    @Autowired
    private ISysFileInfoService sysFileInfoService;

    /**
     * 上传单个分片
     *
     * @param file        分片文件
     * @param fileId      文件唯一标识（SHA-256 hash）
     * @param chunkIndex  分片索引
     * @param totalChunks 总分片数
     * @param fileName    原始文件名
     */
    @PostMapping("/common/upload/chunk")
    public AjaxResult uploadChunk(
            MultipartFile file,
            String fileId,
            int chunkIndex,
            int totalChunks,
            String fileName
    ) {
        try {
            // 校验参数
            if (file.isEmpty() || fileId == null || fileId.isEmpty()) {
                return AjaxResult.error("分片参数不完整");
            }

            // 分片存储目录: {profile}/chunks/{fileId}/
            String chunkDir = XiaoHeConfig.getProfile() + "/chunks/" + fileId;
            Path chunkPath = Paths.get(chunkDir, String.valueOf(chunkIndex));

            // 确保目录存在
            Files.createDirectories(chunkPath.getParent());

            // 写入分片文件
            file.transferTo(chunkPath.toFile());

            return AjaxResult.success().put("chunkIndex", chunkIndex);
        } catch (Exception e) {
            log.error("分片上传失败: fileId={}, chunkIndex={}", fileId, chunkIndex, e);
            return AjaxResult.error("分片上传失败: " + e.getMessage());
        }
    }

    /**
     * 合并所有分片
     *
     * @param fileId      文件唯一标识
     * @param totalChunks 总分片数
     * @param fileName    原始文件名
     * @param fileSize    文件大小（字节）
     */
    @PostMapping("/common/upload/merge")
    public AjaxResult mergeChunks(
            String fileId,
            int totalChunks,
            String fileName,
            long fileSize
    ) {
        String chunkDir = XiaoHeConfig.getProfile() + "/chunks/" + fileId;
        try {
            // 校验所有分片存在
            for (int i = 0; i < totalChunks; i++) {
                Path chunkPath = Paths.get(chunkDir, String.valueOf(i));
                if (!Files.exists(chunkPath)) {
                    return AjaxResult.error("分片 " + i + " 不存在，请重新上传");
                }
            }

            // 生成最终文件路径（与 CommonController 保持一致）
            String datePath = new java.text.SimpleDateFormat("yyyy/MM/dd").format(new java.util.Date());
            String uuid = UUID.randomUUID().toString().replace("-", "");
            String extension = "";
            int dotIndex = fileName.lastIndexOf(".");
            if (dotIndex > 0) {
                extension = fileName.substring(dotIndex).toLowerCase();
            }
            String newFileName = datePath + "/" + uuid + extension;
            String uploadDir = XiaoHeConfig.getUploadPath();
            Path targetPath = Paths.get(uploadDir, newFileName);

            // 确保目标目录存在
            Files.createDirectories(targetPath.getParent());

            // 按序合并分片
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(targetPath))) {
                for (int i = 0; i < totalChunks; i++) {
                    Path chunkPath = Paths.get(chunkDir, String.valueOf(i));
                    Files.copy(chunkPath, out);
                }
            }

            // 验证合并后文件大小
            long mergedSize = Files.size(targetPath);
            if (mergedSize != fileSize) {
                Files.deleteIfExists(targetPath);
                return AjaxResult.error("合并后文件大小不一致，期望 " + fileSize + " 实际 " + mergedSize);
            }

            // 构建返回 URL（与 CommonController 保持一致）
            String url = XiaoHeConfig.getBaseUrlPath() + "/profile/upload/" + newFileName;

            // 创建 SysFileInfo 记录
            SysFileInfo sysFileInfo = new SysFileInfo();
            int sepIndex = newFileName.lastIndexOf("/");
            String objectName = newFileName.substring(sepIndex + 1).toLowerCase();
            int extIndex = objectName.lastIndexOf(".");
            String suffix = extIndex > 0 ? objectName.substring(extIndex + 1) : "";

            String fileSizeInfo = "0kB";
            if (fileSize > 0) {
                String[] unitNames = {"B", "kB", "MB", "GB", "TB", "EB"};
                int digitGroups = Math.min(unitNames.length - 1, (int) (Math.log10(fileSize) / Math.log10(1024)));
                fileSizeInfo = new DecimalFormat("#,##0.##").format(fileSize / Math.pow(1024, digitGroups)) + " " + unitNames[digitGroups];
            }

            sysFileInfo.setFileOriginName(fileName);
            sysFileInfo.setFileSuffix(suffix);
            sysFileInfo.setFileSizeInfo(fileSizeInfo);
            sysFileInfo.setFileObjectName(objectName);
            sysFileInfo.setfileUrl("/profile/upload/" + newFileName);
            sysFileInfo.setDelFlag("N");
            sysFileInfo.setCreateBy(getUsername());
            sysFileInfoService.insertSysFileInfo(sysFileInfo);

            // 返回与 /common/upload 相同格式
            AjaxResult ajax = AjaxResult.success();
            ajax.put("fileName", "/profile/upload/" + newFileName);
            ajax.put("url", url);
            ajax.put("fileId", sysFileInfo.getFileId());
            ajax.put("fileOriginName", fileName);
            ajax.put("fileSuffix", suffix);
            ajax.put("fileSize", fileSizeInfo);

            // 清理分片目录
            deleteChunkDir(chunkDir);

            return ajax;
        } catch (Exception e) {
            log.error("合并分片失败: fileId={}", fileId, e);
            return AjaxResult.error("合并分片失败: " + e.getMessage());
        }
    }

    /**
     * 删除分片临时目录
     */
    private void deleteChunkDir(String chunkDir) {
        try {
            Path dir = Paths.get(chunkDir);
            if (Files.exists(dir)) {
                Files.walk(dir)
                        .sorted((a, b) -> b.compareTo(a)) // 先删文件再删目录
                        .forEach(path -> {
                            try {
                                Files.deleteIfExists(path);
                            } catch (IOException ignored) {
                            }
                        });
            }
        } catch (IOException e) {
            log.warn("清理分片目录失败: {}", chunkDir, e);
        }
    }
}
