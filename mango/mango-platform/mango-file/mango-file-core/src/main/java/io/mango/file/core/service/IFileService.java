package io.mango.file.core.service;

import io.mango.common.vo.PageResult;
import io.mango.file.api.command.CompleteFileUploadPartCommand;
import io.mango.file.api.command.CreateFileUploadPartSignCommand;
import io.mango.file.api.command.CreateFileUploadSessionCommand;
import io.mango.file.api.command.FileArchiveCommand;
import io.mango.file.api.command.FileDeleteCommand;
import io.mango.file.api.command.FileMergePdfCommand;
import io.mango.file.api.command.FilePackageCommand;
import io.mango.file.api.command.FilePackageSizeControlCommand;
import io.mango.file.api.command.SaveFileCommand;
import io.mango.file.api.command.ReplaceFileContentCommand;
import io.mango.file.api.command.UpdateFileRecordCommand;
import io.mango.file.core.service.model.FileDownloadOptions;
import io.mango.file.core.service.model.ServerFilePart;
import io.mango.file.api.query.FileRecordPageQuery;
import io.mango.file.api.vo.FileDownloadVO;
import io.mango.file.api.vo.FilePackageResultVO;
import io.mango.file.api.vo.FilePreviewVO;
import io.mango.file.api.vo.FileRecordVO;
import io.mango.file.api.vo.FileUploadInitVO;
import io.mango.file.api.vo.FileUploadPartSignVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 文件服务。
 */
public interface IFileService {

    FileRecordVO upload(MultipartFile file, SaveFileCommand command);

    List<FileRecordVO> uploadBatch(MultipartFile[] files, SaveFileCommand command);

    FileRecordVO save(SaveFileCommand command);

    FileRecordVO updateMetadata(UpdateFileRecordCommand command);

    FileRecordVO replaceContent(MultipartFile file, ReplaceFileContentCommand command);

    FileRecordVO savePreviewArtifact(SaveFileCommand command);

    FileRecordVO savePreviewArtifact(MultipartFile file, SaveFileCommand command);

    FileRecordVO packageFiles(FilePackageCommand command);

    FilePackageResultVO packageFilesWithSizeControl(FilePackageSizeControlCommand command);

    FileRecordVO mergeToPdf(FileMergePdfCommand command);

    FileRecordVO saveGenerated(byte[] content, SaveFileCommand command);

    PageResult<FileRecordVO> page(FileRecordPageQuery query);

    FileRecordVO get(Long id);

    FilePreviewVO preview(Long id);

    FileDownloadVO download(Long id);

    FileDownloadVO download(FileDownloadOptions options);

    FileDownloadVO downloadForService(Long id);

    /**
     * 按公开下载票据校验并读取文件；票据不合法、过期或文件不可见时统一返回文件不存在。
     *
     * @param token 文件信息返回的 {@code publicUrl} 中的票据
     * @return 文件下载流
     */
    FileDownloadVO downloadByPublicUrl(String token);

    Boolean archive(FileArchiveCommand command);

    Boolean delete(FileDeleteCommand command);

    FileUploadInitVO createUploadSession(CreateFileUploadSessionCommand command);

    FileUploadPartSignVO createUploadPartSign(Long sessionId, CreateFileUploadPartSignCommand command);

    Boolean uploadServerPart(ServerFilePart part);

    Boolean completeUploadPart(Long sessionId, CompleteFileUploadPartCommand command);

    FileRecordVO completeUploadSession(Long sessionId);

    Boolean abortUploadSession(Long sessionId);
}
