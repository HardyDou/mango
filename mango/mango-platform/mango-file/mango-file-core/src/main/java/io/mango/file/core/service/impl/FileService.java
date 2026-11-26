package io.mango.file.core.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.mango.common.result.Require;
import io.mango.common.vo.PageResult;
import io.mango.file.api.IFileContentProvider;
import io.mango.file.api.command.CompleteFileUploadPartCommand;
import io.mango.file.api.command.CreateFileUploadPartSignCommand;
import io.mango.file.api.command.CreateFileUploadSessionCommand;
import io.mango.file.api.command.FileArchiveCommand;
import io.mango.file.api.command.FileDeleteCommand;
import io.mango.file.api.command.FileMergePdfCommand;
import io.mango.file.api.command.FileMergePdfEntryCommand;
import io.mango.file.api.command.FilePackageCommand;
import io.mango.file.api.command.FilePackageEntryCommand;
import io.mango.file.api.command.FilePackageSizeControlCommand;
import io.mango.file.api.command.ReplaceFileContentCommand;
import io.mango.file.api.command.SaveFileCommand;
import io.mango.file.api.command.UpdateFileRecordCommand;
import io.mango.file.api.enums.FileAccessLevel;
import io.mango.file.api.enums.FileAccessMode;
import io.mango.file.api.enums.FileCode;
import io.mango.file.api.enums.FileDuplicateNameStrategy;
import io.mango.file.api.enums.FileInstantUploadScope;
import io.mango.file.api.enums.FileMergeTargetFormat;
import io.mango.file.api.enums.FileObjectStatus;
import io.mango.file.api.enums.FileObjectNameStrategy;
import io.mango.file.api.enums.FileRecordStatus;
import io.mango.file.api.enums.FileUploadMode;
import io.mango.file.api.enums.FileUploadSessionStatus;
import io.mango.file.api.query.FileRecordPageQuery;
import io.mango.file.api.vo.FileDownloadVO;
import io.mango.file.api.vo.FilePackageResultVO;
import io.mango.file.api.vo.FilePreviewVO;
import io.mango.file.api.vo.FileRecordVO;
import io.mango.file.api.vo.FileSettingsVO;
import io.mango.file.api.vo.FileUploadInitVO;
import io.mango.file.api.vo.FileUploadPartSignVO;
import io.mango.file.core.entity.FileDirectoryEntity;
import io.mango.file.core.entity.FileHashMappingEntity;
import io.mango.file.core.entity.FileObjectEntity;
import io.mango.file.core.entity.FileRecordEntity;
import io.mango.file.core.entity.FileStorageConfigEntity;
import io.mango.file.core.entity.FileUploadPartEntity;
import io.mango.file.core.entity.FileUploadSessionEntity;
import io.mango.file.core.mapper.FileDirectoryMapper;
import io.mango.file.core.mapper.FileHashMappingMapper;
import io.mango.file.core.mapper.FileObjectMapper;
import io.mango.file.core.mapper.FileRecordMapper;
import io.mango.file.core.mapper.FileUploadPartMapper;
import io.mango.file.core.mapper.FileUploadSessionMapper;
import io.mango.file.core.service.IFileDirectoryService;
import io.mango.file.core.service.IFileService;
import io.mango.file.core.service.IFileSettingsService;
import io.mango.file.core.service.IFileStorageConfigService;
import io.mango.file.core.service.model.EnabledFileStorageKey;
import io.mango.file.core.service.model.FileDownloadOptions;
import io.mango.file.core.service.model.ServerFilePart;
import io.mango.file.core.storage.CompletedUploadPart;
import io.mango.file.core.storage.FileObject;
import io.mango.file.core.storage.FileStorageRouter;
import io.mango.file.core.storage.MultipartUpload;
import io.mango.file.core.storage.UploadPartSign;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.infra.fileproc.convert.ConvertApi;
import io.mango.infra.fileproc.convert.command.ConvertCommand;
import io.mango.infra.fileproc.convert.enums.ConvertFormat;
import io.mango.infra.fileproc.convert.vo.ConvertResultVO;
import io.mango.infra.fileproc.compress.FileCompressApi;
import io.mango.infra.fileproc.compress.command.CompressFileCommand;
import io.mango.infra.fileproc.compress.enums.FileCompression;
import io.mango.infra.fileproc.compress.vo.CompressFileResultVO;
import io.mango.infra.fileproc.render.RenderApi;
import io.mango.infra.fileproc.render.command.MergePdfCommand;
import io.mango.infra.fileproc.render.vo.PdfOperationResultVO;
import io.mango.infra.fileproc.render.vo.PdfSourceVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
/**
 * 文件服务实现。
 */
@Service
@RequiredArgsConstructor
@Slf4j
@SuppressFBWarnings(value = "EI_EXPOSE_REP2",
        justification = "Spring collaborators are container-managed shared services; defensive copies are not applicable.")
public class FileService implements IFileService, IFileContentProvider {
    private static final DateTimeFormatter DATE_PATH = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final int BIZ_META_MAX_LENGTH = 4000;
    private static final long DEFAULT_CHUNK_SIZE = 10L * 1024 * 1024;
    private static final long MIN_CHUNK_SIZE = 5L * 1024 * 1024;
    private static final long UPLOAD_SESSION_EXPIRE_HOURS = 24L;
    private static final long DEFAULT_ACCESS_EXPIRE_SECONDS = 86400L;
    private static final long DEFAULT_DIRECT_UPLOAD_EXPIRE_SECONDS = 900L;
    private static final int MAX_AUTO_RENAME_ATTEMPTS = 999;
    private static final int HASH_SECOND_SEGMENT_END = 4;
    private static final int MAX_UPLOAD_PARTS = 10000;
    private static final int MERGE_BUFFER_SIZE = 8192;
    private static final String PART_STATUS_COMPLETED = "COMPLETED";
    private static final String NULL_CHARACTER = Character.toString(0);
    private static final Set<ConvertFormat> MERGE_PDF_SOURCE_FORMATS = Set.of(
            ConvertFormat.PDF, ConvertFormat.JPEG, ConvertFormat.PNG,
            ConvertFormat.TIFF, ConvertFormat.DOC, ConvertFormat.DOCX);
    final FileStorageRouter fileStorageRouter;
    final IFileStorageConfigService storageConfigService;
    final IFileSettingsService settingsService;
    final IFileDirectoryService directoryService;
    final FileRecordMapper fileRecordMapper;
    private final FileObjectMapper fileObjectMapper;
    private final FileHashMappingMapper fileHashMappingMapper;
    private final FileUploadSessionMapper fileUploadSessionMapper;
    private final FileUploadPartMapper fileUploadPartMapper;
    private final FileDirectoryMapper fileDirectoryMapper;
    private final ObjectMapper objectMapper;
    private final FileAccessUrlAssembler fileAccessUrlAssembler;
    private final FilePublicUrlTokenCodec filePublicUrlTokenCodec;
    private final List<FileCompressApi> fileCompressApis;
    private final List<ConvertApi> convertApis;
    private final List<RenderApi> renderApis;
    private final FilePackageSizeControlProcessor filePackageSizeControlProcessor;
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileRecordVO upload(MultipartFile file, SaveFileCommand command) {
        Require.notNull(file, FileCode.FILE_EMPTY);
        Require.notNull(command, FileCode.FILE_EMPTY);
        FileInput input = FileInput.fromMultipart(file);
        return save(input, command);
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileRecordVO save(SaveFileCommand command) {
        Require.notNull(command, FileCode.FILE_EMPTY);
        try (FileInput input = FileInput.fromCommand(command)) {
            return save(input, command);
        } catch (IOException e) {
            return Require.fail(FileCode.FILE_READ_FAILED);
        }
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileRecordVO savePreviewArtifact(SaveFileCommand command) {
        Require.notNull(command, FileCode.FILE_EMPTY);
        try (FileInput input = FileInput.fromCommand(command)) {
            return save(input, command, true);
        } catch (IOException e) {
            return Require.fail(FileCode.FILE_READ_FAILED);
        }
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileRecordVO savePreviewArtifact(MultipartFile file, SaveFileCommand command) {
        Require.notNull(file, FileCode.FILE_EMPTY);
        Require.notNull(command, FileCode.FILE_EMPTY);
        return save(FileInput.fromMultipart(file), command, true);
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileRecordVO packageFiles(FilePackageCommand command) {
        Require.notNull(command, FileCode.FILE_EMPTY);
        Require.notEmpty(command.getEntries(), FileCode.FILE_EMPTY);
        String zipFileName = normalizeZipFileName(command.getFileName());
        byte[] content = buildZipPackage(command);
        SaveFileCommand saveCommand = new SaveFileCommand();
        saveCommand.setInputStream(new ByteArrayInputStream(content));
        saveCommand.setFileName(zipFileName);
        saveCommand.setFileSize((long) content.length);
        saveCommand.setContentType("application/zip");
        saveCommand.setPurpose(command.getPurpose());
        saveCommand.setAccessLevel(command.getAccessLevel());
        saveCommand.setBizType(command.getBizType());
        saveCommand.setBizId(command.getBizId());
        saveCommand.setBizMeta(command.getBizMeta());
        saveCommand.setDirectoryId(command.getDirectoryId());
        return save(saveCommand);
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FilePackageResultVO packageFilesWithSizeControl(FilePackageSizeControlCommand command) {
        FilePackageSizeControlCommand requiredCommand = Require.nonNull(command, FileCode.FILE_EMPTY);
        Require.notEmpty(requiredCommand.getEntries(), FileCode.FILE_EMPTY);
        String zipFileName = normalizeZipFileName(requiredCommand.getFileName());
        try (FilePackageSizeControlProcessor.PackageBuild build = filePackageSizeControlProcessor.process(
                requiredCommand, this::downloadForService);
             FileInput input = FileInput.fromPath(build.zipPath(), zipFileName, "application/zip")) {
            SaveFileCommand saveCommand = packageSaveCommand(requiredCommand, zipFileName, input.fileSize);
            FilePackageResultVO result = build.result();
            result.setFile(save(input, saveCommand));
            result.setActualPackageSizeBytes(input.fileSize);
            return result;
        } catch (IOException ex) {
            return Require.fail(FileCode.FILE_STORE_FAILED);
        }
    }
    private SaveFileCommand packageSaveCommand(FilePackageCommand command, String fileName, long fileSize) {
        SaveFileCommand saveCommand = new SaveFileCommand();
        saveCommand.setFileName(fileName);
        saveCommand.setFileSize(fileSize);
        saveCommand.setContentType("application/zip");
        saveCommand.setPurpose(command.getPurpose());
        saveCommand.setAccessLevel(command.getAccessLevel());
        saveCommand.setBizType(command.getBizType());
        saveCommand.setBizId(command.getBizId());
        saveCommand.setBizMeta(command.getBizMeta());
        saveCommand.setDirectoryId(command.getDirectoryId());
        return saveCommand;
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileRecordVO mergeToPdf(FileMergePdfCommand command) {
        Require.notNull(command, FileCode.FILE_EMPTY);
        Require.notEmpty(command.getEntries(), FileCode.FILE_EMPTY);
        FileMergeTargetFormat targetFormat = resolveMergeTargetFormat(command.getTargetFormat());
        String pdfFileName = normalizePdfFileName(command.getFileName());
        byte[] content = buildMergedPdf(command, pdfFileName);
        SaveFileCommand saveCommand = new SaveFileCommand();
        saveCommand.setInputStream(new ByteArrayInputStream(content));
        saveCommand.setFileName(pdfFileName);
        saveCommand.setFileSize((long) content.length);
        saveCommand.setContentType(targetFormat.contentType());
        saveCommand.setPurpose(command.getPurpose());
        saveCommand.setAccessLevel(command.getAccessLevel());
        saveCommand.setBizType(command.getBizType());
        saveCommand.setBizId(command.getBizId());
        saveCommand.setBizMeta(command.getBizMeta());
        saveCommand.setDirectoryId(command.getDirectoryId());
        return save(saveCommand);
    }
    private byte[] buildZipPackage(FilePackageCommand command) {
        Set<String> paths = new HashSet<>();
        try (java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
             ZipOutputStream zipOutput = new ZipOutputStream(output)) {
            for (FilePackageEntryCommand entry : command.getEntries()) {
                Require.notNull(entry, FileCode.FILE_EMPTY);
                Require.notNull(entry.getFileId(), FileCode.FILE_NOT_FOUND);
                FileDownloadVO download = compressDownload(downloadForService(entry.getFileId()),
                        entryCompression(command, entry),
                        entryTargetSize(command, entry));
                String path = normalizeZipEntryPath(resolveZipEntryPath(entry.getPath(), download.fileName()));
                Require.isTrue(paths.add(path), FileCode.FILE_NAME_DUPLICATED);
                zipOutput.putNextEntry(new ZipEntry(path));
                try (InputStream inputStream = download.inputStream()) {
                    inputStream.transferTo(zipOutput);
                }
                zipOutput.closeEntry();
            }
            zipOutput.finish();
            return output.toByteArray();
        } catch (IOException e) {
            return Require.fail(FileCode.FILE_STORE_FAILED);
        }
    }
    private byte[] buildMergedPdf(FileMergePdfCommand command, String pdfFileName) {
        List<PdfSourceVO> sources = new ArrayList<>();
        for (FileMergePdfEntryCommand entry : command.getEntries()) {
            Require.notNull(entry, FileCode.FILE_EMPTY);
            Require.notNull(entry.getFileId(), FileCode.FILE_NOT_FOUND);
            FileDownloadVO download = downloadForService(entry.getFileId());
            byte[] pdfContent = convertToPdf(download);
            sources.add(new PdfSourceVO(resolvePdfSourceName(entry, download), new ByteArrayInputStream(pdfContent)));
        }
        RenderApi renderApi = renderApis.stream()
                .findFirst()
                .orElseGet(() -> Require.fail(FileCode.FILE_READ_FAILED));
        try {
            PdfOperationResultVO result = renderApi.mergePdf(new MergePdfCommand(
                    pdfFileName, sources,
                    Boolean.TRUE.equals(command.getRebuildBookmark()),
                    Boolean.TRUE.equals(command.getAddPageNumber())));
            return result.content();
        } catch (RuntimeException ex) {
            return Require.fail(FileCode.FILE_READ_FAILED);
        }
    }
    private byte[] convertToPdf(FileDownloadVO download) {
        Require.notNull(download, FileCode.FILE_NOT_FOUND);
        ConvertFormat sourceFormat = resolveSourceFormat(download);
        try (InputStream inputStream = download.inputStream()) {
            if (sourceFormat == ConvertFormat.PDF) {
                return inputStream.readAllBytes();
            }
            ConvertApi convertApi = convertApis.stream()
                    .filter(api -> api.canConvert(sourceFormat, ConvertFormat.PDF))
                    .findFirst()
                    .orElseGet(() -> Require.fail(FileCode.FILE_EXTENSION_NOT_ALLOWED));
            ConvertResultVO result = convertApi.convert(ConvertCommand.builder()
                    .sourceFormat(sourceFormat)
                    .targetFormat(ConvertFormat.PDF)
                    .inputStream(inputStream)
                    .fileName(download.fileName())
                    .build());
            return result.content();
        } catch (IOException ex) {
            return Require.fail(FileCode.FILE_READ_FAILED);
        } catch (RuntimeException ex) {
            return Require.fail(FileCode.FILE_READ_FAILED);
        }
    }
    private ConvertFormat resolveSourceFormat(FileDownloadVO download) {
        String extension = fileExt(normalizeFileName(download.fileName()));
        ConvertFormat format = ConvertFormat.parse(extension)
                .orElseGet(() -> parseContentType(download.contentType()));
        Require.notNull(format, FileCode.FILE_EXTENSION_NOT_ALLOWED);
        Require.isTrue(MERGE_PDF_SOURCE_FORMATS.contains(format), FileCode.FILE_EXTENSION_NOT_ALLOWED);
        return format;
    }
    private ConvertFormat parseContentType(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return null;
        }
        String normalized = contentType.toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "application/pdf" -> ConvertFormat.PDF;
            case "image/jpeg" -> ConvertFormat.JPEG;
            case "image/png" -> ConvertFormat.PNG;
            case "image/tiff" -> ConvertFormat.TIFF;
            case "application/msword" -> ConvertFormat.DOC;
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> ConvertFormat.DOCX;
            default -> null;
        };
    }
    private String resolvePdfSourceName(FileMergePdfEntryCommand entry, FileDownloadVO download) {
        if (StringUtils.hasText(entry.getTitle())) {
            return normalizeFileName(entry.getTitle());
        }
        return normalizeFileName(download.fileName());
    }
    private FileMergeTargetFormat resolveMergeTargetFormat(String targetFormat) {
        try {
            return FileMergeTargetFormat.of(targetFormat);
        } catch (IllegalArgumentException ex) {
            return Require.fail(FileCode.FILE_EXTENSION_NOT_ALLOWED);
        }
    }
    private FileRecordVO save(FileInput input, SaveFileCommand command) {
        return save(input, command, false);
    }
    private FileRecordVO save(FileInput input, SaveFileCommand command, boolean previewArtifact) {
        validateUpload(input, previewArtifact);
        Long tenantId = requireTenantId();
        Long userId = MangoContextHolder.userId();
        Long resolvedDirectoryId = normalizeDirectoryId(command.getDirectoryId());
        directoryService.selectVisible(resolvedDirectoryId);
        FileSettingsVO settings = settingsService.current();
        String originalFilename = resolveFileName(tenantId, resolvedDirectoryId, normalizeFileName(input.fileName), settings);
        String fileExt = fileExt(originalFilename);
        validateExtension(fileExt, settings);
        validateContentType(input.contentType, settings);
        String normalizedBizMeta = normalizeBizMeta(command.getBizMeta());
        String hash = sha256(input);
        FileStorageConfigEntity storageConfig = activeStorageConfig();
        FileObjectEntity fileObject = findInstantUploadObject(tenantId, storageConfig, hash, input.fileSize, settings);
        if (fileObject == null) {
            String objectName = generateObjectName(storageConfig, tenantId, resolvedDirectoryId, originalFilename, fileExt, hash, settings);
            try (InputStream uploadInput = input.openStream()) {
                fileStorageRouter.putObject(storageConfig, objectName, uploadInput, input.fileSize, input.contentType);
            } catch (Exception e) {
                return Require.fail(FileCode.FILE_STORE_FAILED);
            }
            fileObject = createOrReuseFileObject(tenantId, storageConfig, objectName, hash,
                    input.fileSize, input.contentType, 0L);
            createHashMapping(tenantId, storageConfig, hash, input.fileSize, fileObject, settings);
        }
        FileRecordEntity entity = createFileRecord(tenantId,
                userId, fileObject, originalFilename, fileExt,
                input.fileSize, input.contentType, hash,
                command.getPurpose(), command.getAccessLevel(),
                command.getBizType(), command.getBizId(),
                normalizedBizMeta, resolvedDirectoryId,
                settings);
        fileRecordMapper.insert(entity);
        incrementObjectRefCount(fileObject.getId());
        return toVO(entity);
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileRecordVO updateMetadata(UpdateFileRecordCommand command) {
        Require.notNull(command, FileCode.FILE_NOT_FOUND);
        return editOperations().updateMetadata(command);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileRecordVO replaceContent(MultipartFile file, ReplaceFileContentCommand command) {
        Require.notNull(command, FileCode.FILE_NOT_FOUND);
        Require.notNull(file, FileCode.FILE_EMPTY);
        return editOperations().replaceContent(file, command);
    }

    private FileEditOperations editOperations() {
        return new FileEditOperations(this);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<FileRecordVO> uploadBatch(MultipartFile[] files, SaveFileCommand command) {
        Require.notNull(command, FileCode.FILE_EMPTY);
        Require.notEmpty(files == null ? List.of() : List.of(files), FileCode.FILE_EMPTY);
        List<FileRecordVO> result = List.of(files).stream()
                .filter(item -> item != null && !item.isEmpty())
                .map(item -> upload(item, command))
                .collect(Collectors.toList());
        return result;
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileRecordVO saveGenerated(byte[] content, SaveFileCommand command) {
        Require.notNull(content, FileCode.FILE_EMPTY);
        Require.notNull(command, FileCode.FILE_EMPTY);
        Long tenantId = requireTenantId();
        Long userId = MangoContextHolder.userId();
        String originalFilename = normalizeFileName(command.getFileName());
        String fileExt = fileExt(originalFilename);
        FileSettingsVO settings = settingsService.current();
        validateExtension(fileExt, settings);
        validateContentType(command.getContentType(), settings);
        FileStorageConfigEntity storageConfig = activeStorageConfig();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String hash = HexFormat.of().formatHex(digest.digest(content));
            Long fileSize = (long) content.length;
            FileObjectEntity fileObject = findInstantUploadObject(tenantId, storageConfig, hash, fileSize, settings);
            if (fileObject == null) {
                fileObject = findCompletedObject(storageConfig, hash, fileSize);
            }
            if (fileObject == null) {
                String objectName = generateObjectName(storageConfig, tenantId, 0L, originalFilename, fileExt, hash, settings);
                fileStorageRouter.putObject(storageConfig, objectName, new ByteArrayInputStream(content), content.length, command.getContentType());
                fileObject = createOrReuseFileObject(tenantId, storageConfig, objectName, hash,
                        fileSize, command.getContentType(), 0L);
                createHashMapping(tenantId, storageConfig, hash, fileSize, fileObject, settings);
            }
            FileRecordEntity entity = createFileRecord(tenantId,
                    userId,
                    fileObject,
                    originalFilename,
                    fileExt,
                    fileSize,
                    command.getContentType(),
                    hash,
                    command.getPurpose(),
                    FileAccessLevel.PRIVATE.name(),
                    command.getBizType(),
                    command.getBizId(),
                    null,
                    0L,
                    settings);
            fileRecordMapper.insert(entity);
            incrementObjectRefCount(fileObject.getId());
            return toVO(entity);
        } catch (Exception e) {
            return Require.fail(FileCode.FILE_STORE_FAILED);
        }
    }
    @Override
    public PageResult<FileRecordVO> page(FileRecordPageQuery query) {
        FileRecordPageQuery resolved = query == null ? new FileRecordPageQuery() : query;
        IPage<FileRecordEntity> page = fileRecordMapper.selectPage(
                new Page<>(resolved.getPage(), resolved.getSize()),
                wrapper(resolved));
        List<FileRecordVO> records = page.getRecords().stream()
                .map(this::toVO)
                .collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }
    @Override
    public FileRecordVO get(Long id) {
        return toVO(selectVisible(id));
    }
    @Override
    public FilePreviewVO preview(Long id) {
        FileRecordEntity record = selectVisible(id);
        FileSettingsVO settings = settingsService.current();
        FilePreviewVO vo = new FilePreviewVO();
        vo.setId(record.getId());
        vo.setFileName(record.getFileName());
        vo.setFileExt(record.getFileExt());
        vo.setFileSize(record.getFileSize());
        vo.setContentType(record.getContentType());
        vo.setPreviewable(isPreviewable(record));
        fillDirectAccess(vo, record, settings);
        return vo;
    }
    @Override
    public FileDownloadVO download(Long id) {
        return downloadForService(id);
    }
    @Override
    public FileDownloadVO download(FileDownloadOptions options) {
        Require.notNull(options, FileCode.FILE_NOT_FOUND);
        return compressDownload(downloadForService(options.getId()), options.getCompression(), options.getPerFileTargetSizeBytes());
    }

    @Override
    public FileDownloadVO downloadForService(Long id) {
        return toDownload(selectVisible(id), FileCode.FILE_STATUS_INVALID);
    }

    @Override
    public FileDownloadVO downloadByPublicUrl(String token) {
        FilePublicUrlTokenCodec.Claim claim = filePublicUrlTokenCodec.verify(token, Instant.now())
                .orElseGet(() -> Require.fail(FileCode.FILE_NOT_FOUND));
        MangoContextSnapshot previous = MangoContextHolder.get();
        try {
            MangoContextHolder.set(previous.withRequest(previous.requestId(), previous.traceId(),
                    String.valueOf(claim.tenantId()), previous.appCode(), previous.clientIp()));
            FileRecordEntity record = selectVisible(claim.fileId());
            Require.isTrue(claim.tenantId().equals(record.getTenantIdAsLong()), FileCode.FILE_NOT_FOUND);
            return toDownload(record, FileCode.FILE_NOT_FOUND);
        } finally {
            MangoContextHolder.set(previous);
        }
    }

    private FileDownloadVO toDownload(FileRecordEntity record, FileCode statusCode) {
        Require.isTrue(FileRecordStatus.COMPLETED.value() == record.getStatus(), statusCode);
        StoredObject storedObject = resolveStoredObject(record);
        FileObject object = fileStorageRouter.getObject(storedObject.storageConfig(), storedObject.objectName());
        String contentType = StringUtils.hasText(record.getContentType()) ? record.getContentType() : object.contentType();
        return new FileDownloadVO(object.inputStream(), record.getFileName(), contentType, object.contentLength());
    }

    private FileDownloadVO compressDownload(FileDownloadVO download, String compressionValue, Long targetSizeBytes) {
        FileCompression compression = resolveCompression(compressionValue);
        validateTargetSize(targetSizeBytes);
        if (!compression.enabled() || download == null || download.inputStream() == null || fileCompressApis.isEmpty()) {
            return download;
        }
        FileCompressApi compressApi = fileCompressApis.stream()
                .filter(api -> api.supports(download.fileName(), download.contentType()))
                .findFirst()
                .orElse(null);
        if (compressApi == null) {
            return download;
        }
        try (InputStream inputStream = download.inputStream()) {
            CompressFileResultVO result = compressApi.compress(new CompressFileCommand(
                    download.fileName(),
                    download.contentType(),
                    inputStream,
                    compression,
                    targetSizeBytes));
            return new FileDownloadVO(new ByteArrayInputStream(result.content()),
                    result.fileName(),
                    result.contentType(),
                    result.compressedSize());
        } catch (Exception ex) {
            return Require.fail(FileCode.FILE_READ_FAILED);
        }
    }

    private String entryCompression(FilePackageCommand command, FilePackageEntryCommand entry) {
        return StringUtils.hasText(entry.getCompression()) ? entry.getCompression() : command.getCompression();
    }

    private Long entryTargetSize(FilePackageCommand command, FilePackageEntryCommand entry) {
        return entry.getTargetSizeBytes() == null ? command.getPerFileTargetSizeBytes() : entry.getTargetSizeBytes();
    }

    private FileCompression resolveCompression(String compression) {
        try {
            return FileCompression.of(compression);
        } catch (IllegalArgumentException ex) {
            return Require.fail(FileCode.FILE_COMPRESSION_INVALID);
        }
    }

    private void validateTargetSize(Long targetSizeBytes) {
        if (targetSizeBytes != null) {
            Require.isTrue(targetSizeBytes > 0, FileCode.FILE_COMPRESSION_INVALID);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean archive(FileArchiveCommand command) {
        Require.notNull(command, FileCode.FILE_STATUS_INVALID);
        FileRecordEntity record = selectVisible(command.getId());
        record.setStatus(FileRecordStatus.ARCHIVED.value());
        record.setArchived(1);
        record.setUpdatedBy(MangoContextHolder.userId());
        record.setUpdatedTime(LocalDateTime.now());
        boolean updated = fileRecordMapper.updateById(record) > 0;
        if (updated && record.getObjectId() != null) {
            decrementObjectRefCount(record.getObjectId());
        }
        if (updated && Boolean.TRUE.equals(settingsService.current().getPhysicalDeleteEnabled())) {
            removePhysicalObjectIfUnreferenced(record);
        }
        return updated;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean delete(FileDeleteCommand command) {
        Require.notNull(command, FileCode.FILE_STATUS_INVALID);
        Require.notEmpty(command.getIds(), FileCode.FILE_NOT_FOUND);
        List<Long> ids = command.getIds().stream()
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Require.notEmpty(ids, FileCode.FILE_NOT_FOUND);
        List<FileRecordEntity> records = selectVisible(ids);
        Require.isTrue(records.size() == ids.size(), FileCode.FILE_NOT_FOUND);
        LocalDateTime now = LocalDateTime.now();
        Long userId = MangoContextHolder.userId();
        for (FileRecordEntity record : records) {
            record.setStatus(FileRecordStatus.DELETED.value());
            record.setArchived(1);
            record.setUpdatedBy(userId);
            record.setUpdatedTime(now);
            fileRecordMapper.updateById(record);
            if (record.getObjectId() != null) {
                decrementObjectRefCount(record.getObjectId());
            }
        }
        if (Boolean.TRUE.equals(settingsService.current().getPhysicalDeleteEnabled())) {
            records.forEach(this::removePhysicalObjectIfUnreferenced);
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileUploadInitVO createUploadSession(CreateFileUploadSessionCommand command) {
        Require.notNull(command, FileCode.FILE_EMPTY);
        Long tenantId = requireTenantId();
        Long userId = MangoContextHolder.userId();
        FileSettingsVO settings = settingsService.current();
        Require.isTrue(!Boolean.FALSE.equals(settings.getMultipartEnabled()), FileCode.FILE_UPLOAD_SESSION_INVALID);
        Require.isTrue(command.getFileSize() <= settings.getMaxSize(), FileCode.FILE_SIZE_EXCEEDED);
        UploadSessionTarget target = resolveUploadSessionTarget(command, settings, tenantId);
        validateExtension(target.fileExt(), settings);
        validateContentType(command.getContentType(), settings);
        String fileHash = trimToNull(command.getFileHash());
        FileObjectEntity instantObject = findInstantUploadObject(
                tenantId, target.storageConfig(), fileHash, command.getFileSize(), settings);
        if (instantObject != null) {
            return instantSessionResult(command, target, fileHash, instantObject, settings);
        }
        long chunkSize = resolveChunkSize(command.getChunkSize());
        int totalParts = resolveTotalParts(command.getTotalParts(), command.getFileSize(), chunkSize);
        String objectName = generateObjectName(target.storageConfig(), tenantId, target.directoryId(),
                target.fileName(), target.fileExt(), fileHash, settings);
        // A browser without Web Crypto cannot provide a hash. Keep that path on server chunks so
        // the server can calculate the final hash while merging instead of requiring S3 metadata.
        FileUploadMode uploadMode = StringUtils.hasText(fileHash)
                && fileStorageRouter.supportsMultipartUpload(target.storageConfig())
                ? FileUploadMode.S3_MULTIPART : FileUploadMode.SERVER_CHUNK;
        String storageUploadId = null;
        if (uploadMode == FileUploadMode.S3_MULTIPART) {
            MultipartUpload upload = fileStorageRouter.initiateMultipartUpload(
                    target.storageConfig(), objectName, command.getContentType());
            storageUploadId = upload.uploadId();
        }
        FileUploadSessionEntity session = new FileUploadSessionEntity();
        session.setTenantId(tenantId);
        session.setStorageConfigId(normalizedStorageConfigId(target.storageConfig()));
        session.setStorageType(target.storageConfig().getStorageType());
        session.setBucketName(target.storageConfig().getBucketName());
        session.setObjectName(objectName);
        session.setUploadMode(uploadMode.name());
        session.setStorageUploadId(storageUploadId);
        session.setFileName(target.fileName());
        session.setFileExt(target.fileExt());
        session.setFileHash(fileHash);
        session.setFileSize(command.getFileSize());
        session.setContentType(trimToNull(command.getContentType()));
        session.setChunkSize(chunkSize);
        session.setTotalParts(totalParts);
        session.setUploadedParts(0);
        session.setStatus(FileUploadSessionStatus.INIT.name());
        session.setExpiresAt(LocalDateTime.now().plusHours(UPLOAD_SESSION_EXPIRE_HOURS));
        session.setPurpose(target.replaceTarget() == null
                ? trimToNull(command.getPurpose())
                : editOperations().metadataValue(command.getPurpose(), target.replaceTarget().getPurpose()));
        session.setAccessLevel(target.replaceTarget() == null
                ? resolveAccessLevel(command.getAccessLevel(), settings).name()
                : (command.getAccessLevel() == null
                    ? target.replaceTarget().getAccessLevel()
                    : resolveAccessLevel(command.getAccessLevel(), settings).name()));
        session.setBizType(target.replaceTarget() == null
                ? trimToNull(command.getBizType())
                : editOperations().metadataValue(command.getBizType(), target.replaceTarget().getBizType()));
        session.setBizId(target.replaceTarget() == null
                ? trimToNull(command.getBizId())
                : editOperations().metadataValue(command.getBizId(), target.replaceTarget().getBizId()));
        session.setBizMeta(target.bizMeta());
        session.setDirectoryId(target.directoryId());
        session.setReplaceFileId(target.replaceTarget() == null ? null : target.replaceTarget().getId());
        session.setCreatedBy(userId);
        session.setUpdatedBy(userId);
        LocalDateTime now = LocalDateTime.now();
        session.setCreatedTime(now);
        session.setUpdatedTime(now);
        fileUploadSessionMapper.insert(session);

        FileUploadInitVO vo = new FileUploadInitVO();
        vo.setInstant(false);
        vo.setSessionId(session.getId());
        vo.setUploadMode(session.getUploadMode());
        vo.setStorageUploadId(session.getStorageUploadId());
        vo.setChunkSize(session.getChunkSize());
        vo.setTotalParts(session.getTotalParts());
        vo.setExpiresAt(session.getExpiresAt());
        return vo;
    }

    private record UploadSessionTarget(FileRecordEntity replaceTarget,
                                       Long directoryId,
                                       String fileName,
                                       String fileExt,
                                       FileStorageConfigEntity storageConfig,
                                       String bizMeta) {
    }

    private UploadSessionTarget resolveUploadSessionTarget(CreateFileUploadSessionCommand command,
                                                           FileSettingsVO settings,
                                                           Long tenantId) {
        FileRecordEntity replaceTarget = command.getReplaceFileId() == null
                ? null : editOperations().selectVisibleForUpdate(command.getReplaceFileId());
        if (replaceTarget != null) {
            Require.isTrue(Integer.valueOf(FileRecordStatus.COMPLETED.value()).equals(replaceTarget.getStatus()),
                    FileCode.FILE_STATUS_INVALID);
        }
        Long directoryId = replaceTarget != null && command.getDirectoryId() == null
                ? replaceTarget.getDirectoryId() : normalizeDirectoryId(command.getDirectoryId());
        directoryService.selectVisible(directoryId);
        String fileName = replaceTarget == null
                ? resolveFileName(tenantId, directoryId, normalizeFileName(command.getFileName()), settings)
                : StringUtils.hasText(command.getFileName())
                    ? normalizeFileName(command.getFileName()) : replaceTarget.getFileName();
        String fileExt = fileExt(fileName);
        if (replaceTarget != null) {
            String targetExt = replaceTarget.getFileExt() == null
                    ? "" : replaceTarget.getFileExt().toLowerCase(Locale.ROOT);
            Require.isTrue(fileExt.equals(targetExt), FileCode.FILE_REPLACE_EXTENSION_MISMATCH);
        }
        String bizMeta = command.getBizMeta() == null
                ? (replaceTarget == null ? null : replaceTarget.getBizMeta())
                : normalizeBizMeta(command.getBizMeta());
        FileStorageConfigEntity storageConfig = replaceTarget == null
                ? activeStorageConfig()
                : storageConfigService.getEnabledConfig(new EnabledFileStorageKey(
                        replaceTarget.getStorageConfigId(),
                        replaceTarget.getStorageType(),
                        replaceTarget.getBucketName()));
        return new UploadSessionTarget(replaceTarget, directoryId, fileName, fileExt, storageConfig, bizMeta);
    }

    private FileUploadInitVO instantSessionResult(CreateFileUploadSessionCommand command,
                                                  UploadSessionTarget target,
                                                  String fileHash,
                                                  FileObjectEntity instantObject,
                                                  FileSettingsVO settings) {
        FileUploadInitVO vo = new FileUploadInitVO();
        vo.setInstant(true);
        FileRecordEntity replaceTarget = target.replaceTarget();
        if (replaceTarget == null) {
            FileRecordEntity record = createFileRecord(requireTenantId(),
                    MangoContextHolder.userId(),
                    instantObject,
                    target.fileName(),
                    target.fileExt(),
                    command.getFileSize(),
                    command.getContentType(),
                    fileHash,
                    command.getPurpose(),
                    command.getAccessLevel(),
                    command.getBizType(),
                    command.getBizId(),
                    target.bizMeta(),
                    target.directoryId(),
                    settings);
            fileRecordMapper.insert(record);
            incrementObjectRefCount(instantObject.getId());
            vo.setFileRecord(toVO(record));
            return vo;
        }
        editOperations().applySessionMetadata(replaceTarget, command, target.fileName(),
                target.directoryId(), target.bizMeta(), settings);
        if (fileHash.equals(replaceTarget.getFileHash())
                && command.getFileSize().equals(replaceTarget.getFileSize())) {
            fileRecordMapper.updateById(replaceTarget);
        } else {
            editOperations().applyReplacement(replaceTarget, instantObject, fileHash,
                    command.getFileSize(), command.getContentType(), settings);
        }
        vo.setFileRecord(toVO(replaceTarget));
        return vo;
    }

    @Override
    public FileUploadPartSignVO createUploadPartSign(Long sessionId, CreateFileUploadPartSignCommand command) {
        Require.notNull(command, FileCode.FILE_UPLOAD_PART_INVALID);
        FileUploadSessionEntity session = selectUploadSession(sessionId);
        requireUploadSessionActive(session);
        Require.isTrue(command.getPartNumber() <= session.getTotalParts(), FileCode.FILE_UPLOAD_PART_INVALID);
        Require.isTrue(FileUploadMode.S3_MULTIPART.name().equals(session.getUploadMode()), FileCode.FILE_UPLOAD_SESSION_INVALID);
        FileStorageConfigEntity storageConfig = storageConfigService.getEnabledConfig(storageQuery(session));
        long expireSeconds = positiveOrDefault(settingsService.current().getDirectUploadExpireSeconds(),
                DEFAULT_DIRECT_UPLOAD_EXPIRE_SECONDS);
        UploadPartSign sign = fileStorageRouter.presignedUploadPartUrl(storageConfig,
                session.getObjectName(),
                session.getStorageUploadId(),
                command.getPartNumber(),
                Duration.ofSeconds(expireSeconds));
        FileUploadPartSignVO vo = new FileUploadPartSignVO();
        vo.setPartNumber(sign.partNumber());
        vo.setUploadUrl(sign.uploadUrl());
        vo.setMethod(sign.method());
        vo.setExpireSeconds(sign.expireSeconds());
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean uploadServerPart(ServerFilePart part) {
        Require.notNull(part, FileCode.FILE_UPLOAD_PART_INVALID);
        Long sessionId = part.getSessionId();
        Integer partNumber = part.getPartNumber();
        MultipartFile file = part.getFile();
        Require.notNull(file, FileCode.FILE_EMPTY);
        Require.notNull(partNumber, FileCode.FILE_UPLOAD_PART_INVALID);
        FileUploadSessionEntity session = selectUploadSession(sessionId);
        requireUploadSessionActive(session);
        Require.isTrue(FileUploadMode.SERVER_CHUNK.name().equals(session.getUploadMode()), FileCode.FILE_UPLOAD_SESSION_INVALID);
        Require.isTrue(partNumber >= 1 && partNumber <= session.getTotalParts(), FileCode.FILE_UPLOAD_PART_INVALID);
        Require.isFalse(file.isEmpty(), FileCode.FILE_EMPTY);
        Path target = serverChunkPath(session.getId(), partNumber);
        try (InputStream input = file.getInputStream()) {
            Files.createDirectories(Objects.requireNonNull(target.getParent()));
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            return Require.fail(FileCode.FILE_STORE_FAILED);
        }
        upsertUploadPart(session, partNumber, file.getSize(), null, "server-" + partNumber);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean completeUploadPart(Long sessionId, CompleteFileUploadPartCommand command) {
        Require.notNull(command, FileCode.FILE_UPLOAD_PART_INVALID);
        FileUploadSessionEntity session = selectUploadSession(sessionId);
        requireUploadSessionActive(session);
        Require.isTrue(command.getPartNumber() <= session.getTotalParts(), FileCode.FILE_UPLOAD_PART_INVALID);
        upsertUploadPart(session, command.getPartNumber(), command.getPartSize(), command.getPartHash(), command.getEtag());
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileRecordVO completeUploadSession(Long sessionId) {
        FileUploadSessionEntity session = selectUploadSession(sessionId);
        requireUploadSessionActive(session);
        List<FileUploadPartEntity> parts = fileUploadPartMapper.selectList(new LambdaQueryWrapper<FileUploadPartEntity>()
                .eq(FileUploadPartEntity::getSessionId, session.getId())
                .eq(FileUploadPartEntity::getStatus, PART_STATUS_COMPLETED)
                .orderByAsc(FileUploadPartEntity::getPartNumber));
        Require.isTrue(parts.size() == session.getTotalParts(), FileCode.FILE_UPLOAD_PART_INVALID);
        session.setStatus(FileUploadSessionStatus.COMPLETING.name());
        session.setUpdatedBy(MangoContextHolder.userId());
        session.setUpdatedTime(LocalDateTime.now());
        fileUploadSessionMapper.updateById(session);
        FileStorageConfigEntity storageConfig = storageConfigService.getEnabledConfig(storageQuery(session));
        String resolvedFileHash = completePhysicalUpload(session, storageConfig, parts);
        session.setFileHash(resolvedFileHash);
        FileObjectEntity fileObject = createOrReuseFileObject(session.getTenantIdAsLong(),
                storageConfig,
                session.getObjectName(),
                resolvedFileHash,
                session.getFileSize(),
                session.getContentType(),
                0L);
        createHashMapping(session.getTenantIdAsLong(), storageConfig, resolvedFileHash, session.getFileSize(), fileObject, settingsService.current());
        FileRecordEntity record = session.getReplaceFileId() == null
                ? editOperations().createSessionRecord(session, fileObject, resolvedFileHash)
                : editOperations().replaceSessionRecord(session, fileObject, resolvedFileHash);
        session.setObjectId(fileObject.getId());
        session.setFileRecordId(record.getId());
        session.setStatus(FileUploadSessionStatus.COMPLETED.name());
        session.setUpdatedTime(LocalDateTime.now());
        fileUploadSessionMapper.updateById(session);
        return toVO(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean abortUploadSession(Long sessionId) {
        FileUploadSessionEntity session = selectUploadSession(sessionId);
        if (FileUploadMode.S3_MULTIPART.name().equals(session.getUploadMode())
                && StringUtils.hasText(session.getStorageUploadId())) {
            FileStorageConfigEntity storageConfig = storageConfigService.getEnabledConfig(storageQuery(session));
            fileStorageRouter.abortMultipartUpload(storageConfig, session.getObjectName(), session.getStorageUploadId());
        }
        if (FileUploadMode.SERVER_CHUNK.name().equals(session.getUploadMode())) {
            cleanupServerChunkSession(session.getId());
        }
        session.setStatus(FileUploadSessionStatus.ABORTED.name());
        session.setUpdatedBy(MangoContextHolder.userId());
        session.setUpdatedTime(LocalDateTime.now());
        return fileUploadSessionMapper.updateById(session) > 0;
    }

    private LambdaQueryWrapper<FileRecordEntity> wrapper(FileRecordPageQuery query) {
        LambdaQueryWrapper<FileRecordEntity> wrapper = tenantVisibleWrapper();
        String keyword = trimToNull(query.getKeyword());
        wrapper.and(StringUtils.hasText(keyword), nested -> nested
                .like(FileRecordEntity::getFileName, keyword)
                .or()
                .like(FileRecordEntity::getBizType, keyword)
                .or()
                .like(FileRecordEntity::getBizId, keyword));
        wrapper.eq(StringUtils.hasText(query.getBizType()), FileRecordEntity::getBizType, query.getBizType());
        wrapper.eq(StringUtils.hasText(query.getBizId()), FileRecordEntity::getBizId, query.getBizId());
        wrapper.eq(StringUtils.hasText(query.getPurpose()), FileRecordEntity::getPurpose, query.getPurpose());
        wrapper.eq(query.getDirectoryId() != null, FileRecordEntity::getDirectoryId, normalizeDirectoryId(query.getDirectoryId()));
        wrapper.eq(StringUtils.hasText(query.getAccessLevel()), FileRecordEntity::getAccessLevel, query.getAccessLevel());
        wrapper.eq(query.getStatus() != null, FileRecordEntity::getStatus, query.getStatus());
        if (!Boolean.TRUE.equals(query.getIncludeArchived())) {
            wrapper.eq(FileRecordEntity::getArchived, 0);
        }
        wrapper.orderByDesc(FileRecordEntity::getId);
        return wrapper;
    }

    LambdaQueryWrapper<FileRecordEntity> tenantVisibleWrapper() {
        LambdaQueryWrapper<FileRecordEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(FileRecordEntity::getTenantId, requireTenantId());
        return wrapper;
    }

    private FileRecordEntity selectVisible(Long id) {
        Require.notNull(id, FileCode.FILE_NOT_FOUND);
        FileRecordEntity record = fileRecordMapper.selectOne(tenantVisibleWrapper().eq(FileRecordEntity::getId, id).last("LIMIT 1"));
        Require.notNull(record, FileCode.FILE_NOT_FOUND);
        Require.isFalse(FileRecordStatus.ARCHIVED.value() == record.getStatus()
                || FileRecordStatus.DELETED.value() == record.getStatus()
                || Integer.valueOf(1).equals(record.getArchived()), FileCode.FILE_NOT_FOUND);
        return record;
    }

    private List<FileRecordEntity> selectVisible(List<Long> ids) {
        List<FileRecordEntity> records = fileRecordMapper.selectList(tenantVisibleWrapper()
                .in(FileRecordEntity::getId, ids)
                .eq(FileRecordEntity::getArchived, 0)
                .eq(FileRecordEntity::getStatus, FileRecordStatus.COMPLETED.value()));
        Require.notEmpty(records, FileCode.FILE_NOT_FOUND);
        return records;
    }

    private void validateUpload(FileInput input, boolean previewArtifact) {
        Require.notNull(input, FileCode.FILE_EMPTY);
        FileInput requiredInput = Objects.requireNonNull(input);
        Require.notNull(requiredInput.streamSupplier, FileCode.FILE_EMPTY);
        Require.isFalse(requiredInput.empty, FileCode.FILE_EMPTY);
        long maxSize = settingsService.current().getMaxSize();
        if (!previewArtifact) {
            Require.isTrue(requiredInput.fileSize <= maxSize, FileCode.FILE_SIZE_EXCEEDED);
        }
    }

    void validateExtension(String fileExt, FileSettingsVO settings) {
        String ext = fileExt == null ? "" : fileExt.toLowerCase(Locale.ROOT);
        List<String> blocked = settings.getBlockedExtensions();
        Require.isFalse(blocked != null && blocked.stream().map(item -> item.toLowerCase(Locale.ROOT)).anyMatch(ext::equals),
                FileCode.FILE_EXTENSION_BLOCKED);
        List<String> allowed = settings.getAllowedExtensions();
        Require.isTrue(allowed == null || allowed.isEmpty()
                        || allowed.stream().map(item -> item.toLowerCase(Locale.ROOT)).anyMatch(ext::equals),
                FileCode.FILE_EXTENSION_NOT_ALLOWED);
    }

    void validateContentType(String contentType, FileSettingsVO settings) {
        if (!Boolean.TRUE.equals(settings.getContentTypeCheckEnabled())) {
            return;
        }
        String type = StringUtils.hasText(contentType) ? contentType.toLowerCase(Locale.ROOT) : "";
        List<String> blocked = settings.getBlockedContentTypes();
        Require.isFalse(StringUtils.hasText(type) && blocked != null
                        && blocked.stream().map(item -> item.toLowerCase(Locale.ROOT)).anyMatch(type::equals),
                FileCode.FILE_EXTENSION_BLOCKED);
        List<String> allowed = settings.getAllowedContentTypes();
        Require.isTrue(!StringUtils.hasText(type) || allowed == null || allowed.isEmpty()
                        || allowed.stream().map(item -> item.toLowerCase(Locale.ROOT)).anyMatch(type::equals),
                FileCode.FILE_EXTENSION_NOT_ALLOWED);
    }

    Long requireTenantId() {
        Long tenantId = currentTenantId();
        Require.notNull(tenantId, FileCode.FILE_ACCESS_DENIED);
        return tenantId;
    }

    private Long currentTenantId() {
        String tenantId = MangoContextHolder.tenantId();
        if (!StringUtils.hasText(tenantId)) {
            return null;
        }
        try {
            return Long.parseLong(tenantId);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean isPreviewable(FileRecordEntity record) {
        return record != null && record.getId() != null;
    }

    private void fillDirectAccess(FilePreviewVO vo, FileRecordEntity record, FileSettingsVO settings) {
        vo.setDirectAccess(false);
        vo.setPreviewUrl(fileAccessUrlAssembler.previewContentUrl(record.getId()));
        vo.setDownloadUrl(fileAccessUrlAssembler.downloadUrl(record.getId()));
        if (FileAccessMode.of(settings.getAccessMode()) != FileAccessMode.DIRECT) {
            fillConfiguredPreviewUrl(vo, record, settings);
            return;
        }
        StoredObject storedObject = resolveStoredObject(record);
        FileStorageConfigEntity storageConfig = storedObject.storageConfig();
        String objectName = storedObject.objectName();
        if (!shouldUsePresignedUrl(record, settings)) {
            fileStorageRouter.publicGetUrl(storageConfig, objectName, record.getFileName())
                    .ifPresent(url -> {
                        String externalUrl = fileAccessUrlAssembler.directAccessUrl(storageConfig, url);
                        vo.setDirectAccess(true);
                        vo.setPreviewUrl(externalUrl);
                        vo.setDirectPreviewUrl(externalUrl);
                    });
            fileStorageRouter.publicDownloadUrl(storageConfig, objectName, record.getFileName())
                    .ifPresent(url -> {
                        String externalUrl = fileAccessUrlAssembler.directAccessUrl(storageConfig, url);
                        vo.setDirectAccess(true);
                        vo.setDownloadUrl(externalUrl);
                        vo.setDirectDownloadUrl(externalUrl);
                    });
            fillConfiguredPreviewUrl(vo, record, settings);
            return;
        }
        long previewExpireSeconds = positiveOrDefault(
                settings.getPreviewExpireSeconds(), DEFAULT_ACCESS_EXPIRE_SECONDS);
        long downloadExpireSeconds = positiveOrDefault(
                settings.getAccessTokenExpireSeconds(), DEFAULT_ACCESS_EXPIRE_SECONDS);
        fileStorageRouter.presignedGetUrl(storageConfig, objectName, record.getFileName(),
                        Duration.ofSeconds(previewExpireSeconds))
                .ifPresent(url -> {
                    String externalUrl = fileAccessUrlAssembler.directAccessUrl(storageConfig, url);
                    vo.setDirectAccess(true);
                    vo.setPreviewUrl(externalUrl);
                    vo.setDirectPreviewUrl(externalUrl);
                    vo.setDirectPreviewExpireSeconds(previewExpireSeconds);
                });
        fileStorageRouter.presignedDownloadUrl(storageConfig, objectName, record.getFileName(),
                        Duration.ofSeconds(downloadExpireSeconds))
                .ifPresent(url -> {
                    String externalUrl = fileAccessUrlAssembler.directAccessUrl(storageConfig, url);
                    vo.setDirectAccess(true);
                    vo.setDownloadUrl(externalUrl);
                    vo.setDirectDownloadUrl(externalUrl);
                    vo.setDirectDownloadExpireSeconds(downloadExpireSeconds);
                });
        fillConfiguredPreviewUrl(vo, record, settings);
    }

    private void fillConfiguredPreviewUrl(FilePreviewVO vo, FileRecordEntity record, FileSettingsVO settings) {
        if (!requiresPreviewProvider(record, settings)) {
            return;
        }
        long expireSeconds = positiveOrDefault(
                settings.getPreviewExpireSeconds(), DEFAULT_ACCESS_EXPIRE_SECONDS);
        String sourceUrl = StringUtils.hasText(vo.getDirectDownloadUrl()) ? vo.getDirectDownloadUrl() : vo.getDownloadUrl();
        String previewUrl = FilePreviewUrlBuilder.build(settings.getPreviewProviderUrl(), record, sourceUrl, expireSeconds);
        vo.setDocumentPreviewUrl(fileAccessUrlAssembler.externalize(previewUrl));
    }

    private boolean requiresPreviewProvider(FileRecordEntity record, FileSettingsVO settings) {
        return record != null && settings != null && StringUtils.hasText(settings.getPreviewProviderUrl());
    }

    private void fillDirectAccess(FileRecordVO vo, FileRecordEntity record, FileSettingsVO settings) {
        String previewUrl = fileAccessUrlAssembler.previewContentUrl(record.getId());
        vo.setUrl(previewUrl);
        vo.setPreviewUrl(previewUrl);
        vo.setDownloadUrl(fileAccessUrlAssembler.downloadUrl(record.getId()));
        vo.setDirectAccess(false);
        if (FileAccessMode.of(settings.getAccessMode()) != FileAccessMode.DIRECT) {
            return;
        }
        StoredObject storedObject = resolveStoredObject(record);
        FileStorageConfigEntity storageConfig = storedObject.storageConfig();
        String objectName = storedObject.objectName();
        if (!shouldUsePresignedUrl(record, settings)) {
            fileStorageRouter.publicGetUrl(storageConfig, objectName, record.getFileName())
                    .ifPresent(url -> {
                        String externalUrl = fileAccessUrlAssembler.directAccessUrl(storageConfig, url);
                        vo.setDirectAccess(true);
                        vo.setUrl(externalUrl);
                        vo.setPreviewUrl(externalUrl);
                        vo.setDirectPreviewUrl(externalUrl);
                    });
            fileStorageRouter.publicDownloadUrl(storageConfig, objectName, record.getFileName())
                    .ifPresent(url -> {
                        String externalUrl = fileAccessUrlAssembler.directAccessUrl(storageConfig, url);
                        vo.setDirectAccess(true);
                        vo.setDownloadUrl(externalUrl);
                        vo.setDirectDownloadUrl(externalUrl);
                    });
            return;
        }
        long previewExpireSeconds = positiveOrDefault(
                settings.getPreviewExpireSeconds(), DEFAULT_ACCESS_EXPIRE_SECONDS);
        long downloadExpireSeconds = positiveOrDefault(
                settings.getAccessTokenExpireSeconds(), DEFAULT_ACCESS_EXPIRE_SECONDS);
        fileStorageRouter.presignedGetUrl(storageConfig, objectName, record.getFileName(),
                        Duration.ofSeconds(previewExpireSeconds))
                    .ifPresent(url -> {
                        String externalUrl = fileAccessUrlAssembler.directAccessUrl(storageConfig, url);
                        vo.setDirectAccess(true);
                        vo.setUrl(externalUrl);
                        vo.setPreviewUrl(externalUrl);
                        vo.setDirectPreviewUrl(externalUrl);
                        vo.setDirectPreviewExpireSeconds(previewExpireSeconds);
                    });
        fileStorageRouter.presignedDownloadUrl(storageConfig, objectName, record.getFileName(),
                        Duration.ofSeconds(downloadExpireSeconds))
                .ifPresent(url -> {
                    String externalUrl = fileAccessUrlAssembler.directAccessUrl(storageConfig, url);
                    vo.setDirectAccess(true);
                    vo.setDownloadUrl(externalUrl);
                    vo.setDirectDownloadUrl(externalUrl);
                    vo.setDirectDownloadExpireSeconds(downloadExpireSeconds);
                });
    }

    private boolean shouldUsePresignedUrl(FileRecordEntity record, FileSettingsVO settings) {
        if (Boolean.TRUE.equals(settings.getAccessTokenEnabled())) {
            return true;
        }
        FileAccessLevel accessLevel = FileAccessLevel.of(record.getAccessLevel());
        return accessLevel == FileAccessLevel.PRIVATE
                || accessLevel == FileAccessLevel.INTERNAL
                || Boolean.TRUE.equals(settings.getPublicReadRequiresToken());
    }

    private long positiveOrDefault(Long value, long defaultValue) {
        return value != null && value > 0 ? value : defaultValue;
    }

    private void requireUniqueFileName(Long tenantId, Long directoryId, String fileName) {
        LambdaQueryWrapper<FileRecordEntity> wrapper = new LambdaQueryWrapper<FileRecordEntity>()
                .eq(FileRecordEntity::getTenantId, tenantId)
                .eq(FileRecordEntity::getFileName, fileName)
                .eq(FileRecordEntity::getArchived, 0);
        wrapper.eq(directoryId != null, FileRecordEntity::getDirectoryId, directoryId);
        Long count = fileRecordMapper.selectCount(wrapper);
        Require.isTrue(count == 0, FileCode.FILE_NAME_DUPLICATED);
    }

    private String resolveFileName(Long tenantId, Long directoryId, String fileName, FileSettingsVO settings) {
        FileDuplicateNameStrategy strategy = FileDuplicateNameStrategy.of(settings.getDuplicateNameStrategy());
        if (strategy == FileDuplicateNameStrategy.ALLOW) {
            return fileName;
        }
        if (strategy == FileDuplicateNameStrategy.REJECT) {
            requireUniqueFileName(tenantId, duplicateDirectoryId(directoryId, settings), fileName);
            return fileName;
        }
        return autoRenameFileName(tenantId, duplicateDirectoryId(directoryId, settings), fileName);
    }

    private String autoRenameFileName(Long tenantId, Long directoryId, String fileName) {
        if (!fileNameExists(tenantId, directoryId, fileName)) {
            return fileName;
        }
        String base = fileName;
        String ext = "";
        int dot = fileName.lastIndexOf('.');
        if (dot > 0) {
            base = fileName.substring(0, dot);
            ext = fileName.substring(dot);
        }
        for (int index = 1; index <= MAX_AUTO_RENAME_ATTEMPTS; index++) {
            String candidate = base + "(" + index + ")" + ext;
            if (!fileNameExists(tenantId, directoryId, candidate)) {
                return candidate;
            }
        }
        return Require.fail(FileCode.FILE_NAME_DUPLICATED);
    }

    private boolean fileNameExists(Long tenantId, Long directoryId, String fileName) {
        LambdaQueryWrapper<FileRecordEntity> wrapper = new LambdaQueryWrapper<FileRecordEntity>()
                .eq(FileRecordEntity::getTenantId, tenantId)
                .eq(FileRecordEntity::getFileName, fileName)
                .eq(FileRecordEntity::getArchived, 0);
        wrapper.eq(directoryId != null, FileRecordEntity::getDirectoryId, directoryId);
        return fileRecordMapper.selectCount(wrapper) > 0;
    }

    Long duplicateDirectoryId(Long directoryId, FileSettingsVO settings) {
        return Boolean.FALSE.equals(settings.getDuplicateCheckDirectoryScoped()) ? null : directoryId;
    }

    FileAccessLevel resolveAccessLevel(String accessLevel, FileSettingsVO settings) {
        if (StringUtils.hasText(accessLevel)) {
            return FileAccessLevel.of(accessLevel);
        }
        return FileAccessLevel.of(settings.getDefaultAccessLevel());
    }

    Long normalizeDirectoryId(Long value) {
        if (value == null || value.longValue() < 0) {
            return 0L;
        }
        return value;
    }

    String generateObjectName(FileStorageConfigEntity storageConfig,
                                      Long tenantId,
                                      Long directoryId,
                                      String fileName,
                                      String fileExt,
                                      String hash,
                                      FileSettingsVO settings) {
        FileObjectNameStrategy strategy = FileObjectNameStrategy.of(settings.getObjectNameStrategy());
        String datePath = LocalDateTime.now().format(DATE_PATH);
        String id = UUID.randomUUID().toString().replace("-", "");
        String suffix = StringUtils.hasText(fileExt) ? "." + fileExt : "";
        String relative;
        if (strategy == FileObjectNameStrategy.HASH && StringUtils.hasText(hash)) {
            relative = "tenant-" + tenantId + "/sha256/" + hash.substring(0, 2) + "/"
                    + hash.substring(2, HASH_SECOND_SEGMENT_END) + "/" + hash + suffix;
        } else if (strategy == FileObjectNameStrategy.ORIGINAL) {
            relative = "tenant-" + tenantId + "/" + datePath + "/dir-" + normalizeDirectoryId(directoryId) + "/" + id + "-" + normalizeFileName(fileName);
        } else {
            relative = "tenant-" + tenantId + "/" + datePath + "/" + id + suffix;
        }
        String storagePath = normalizeObjectPrefix(storageConfig.getStoragePath());
        return StringUtils.hasText(storagePath) ? storagePath + "/" + relative : relative;
    }

    String sha256(FileInput file) {
        try (InputStream input = file.openStream()) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (DigestInputStream digestInput = new DigestInputStream(input, digest)) {
                digestInput.transferTo(OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException | RuntimeException e) {
            return Require.fail(FileCode.FILE_READ_FAILED);
        }
    }

    private FileStorageConfigEntity activeStorageConfig() {
        FileStorageConfigEntity storageConfig = storageConfigService.activeConfig();
        Require.isTrue(Integer.valueOf(1).equals(storageConfig.getStatus()), FileCode.STORAGE_CONFIG_DISABLED);
        return storageConfig;
    }

    private long resolveChunkSize(Long requestedChunkSize) {
        long chunkSize = requestedChunkSize == null || requestedChunkSize <= 0 ? DEFAULT_CHUNK_SIZE : requestedChunkSize;
        return Math.max(chunkSize, MIN_CHUNK_SIZE);
    }

    private int resolveTotalParts(Integer requestedTotalParts, long fileSize, long chunkSize) {
        int calculated = (int) ((fileSize + chunkSize - 1) / chunkSize);
        if (requestedTotalParts != null) {
            Require.isTrue(requestedTotalParts == calculated, FileCode.FILE_UPLOAD_PART_INVALID);
        }
        Require.isTrue(calculated > 0 && calculated <= MAX_UPLOAD_PARTS, FileCode.FILE_UPLOAD_PART_INVALID);
        return calculated;
    }

    private FileUploadSessionEntity selectUploadSession(Long sessionId) {
        Require.notNull(sessionId, FileCode.FILE_UPLOAD_SESSION_NOT_FOUND);
        FileUploadSessionEntity session = fileUploadSessionMapper.selectOne(new LambdaQueryWrapper<FileUploadSessionEntity>()
                .eq(FileUploadSessionEntity::getTenantId, requireTenantId())
                .eq(FileUploadSessionEntity::getId, sessionId)
                .last("LIMIT 1"));
        Require.notNull(session, FileCode.FILE_UPLOAD_SESSION_NOT_FOUND);
        return session;
    }

    private void requireUploadSessionActive(FileUploadSessionEntity session) {
        Require.isFalse(FileUploadSessionStatus.COMPLETED.name().equals(session.getStatus())
                || FileUploadSessionStatus.ABORTED.name().equals(session.getStatus())
                || FileUploadSessionStatus.FAILED.name().equals(session.getStatus())
                || FileUploadSessionStatus.EXPIRED.name().equals(session.getStatus()), FileCode.FILE_UPLOAD_SESSION_INVALID);
        Require.isTrue(session.getExpiresAt() == null || session.getExpiresAt().isAfter(LocalDateTime.now()),
                FileCode.FILE_UPLOAD_SESSION_INVALID);
    }

    private void upsertUploadPart(FileUploadSessionEntity session,
                                  Integer partNumber,
                                  Long partSize,
                                  String partHash,
                                  String etag) {
        FileUploadPartEntity existing = fileUploadPartMapper.selectOne(new LambdaQueryWrapper<FileUploadPartEntity>()
                .eq(FileUploadPartEntity::getSessionId, session.getId())
                .eq(FileUploadPartEntity::getPartNumber, partNumber)
                .last("LIMIT 1"));
        boolean created = existing == null;
        FileUploadPartEntity part = created ? new FileUploadPartEntity() : existing;
        Long userId = MangoContextHolder.userId();
        part.setTenantId(session.getTenantId());
        part.setSessionId(session.getId());
        part.setPartNumber(partNumber);
        part.setPartSize(partSize);
        part.setPartHash(trimToNull(partHash));
        part.setEtag(trimToNull(etag));
        part.setStatus(PART_STATUS_COMPLETED);
        LocalDateTime now = LocalDateTime.now();
        part.setUpdatedBy(userId);
        part.setUpdatedTime(now);
        if (created) {
            part.setCreatedBy(userId);
            part.setCreatedTime(now);
            fileUploadPartMapper.insert(part);
            session.setUploadedParts(session.getUploadedParts() + 1);
        } else {
            fileUploadPartMapper.updateById(part);
        }
        session.setStatus(FileUploadSessionStatus.UPLOADING.name());
        session.setUpdatedBy(userId);
        session.setUpdatedTime(now);
        fileUploadSessionMapper.updateById(session);
    }

    private String completePhysicalUpload(FileUploadSessionEntity session,
                                          FileStorageConfigEntity storageConfig,
                                          List<FileUploadPartEntity> parts) {
        if (FileUploadMode.S3_MULTIPART.name().equals(session.getUploadMode())) {
            List<CompletedUploadPart> completedParts = parts.stream()
                    .sorted(Comparator.comparing(FileUploadPartEntity::getPartNumber))
                    .map(item -> new CompletedUploadPart(item.getPartNumber(), item.getEtag()))
                    .collect(Collectors.toList());
            fileStorageRouter.completeMultipartUpload(storageConfig,
                    session.getObjectName(),
                    session.getStorageUploadId(),
                    completedParts);
            return session.getFileHash();
        }
        Path merged = null;
        MessageDigest digest = StringUtils.hasText(session.getFileHash()) ? null : newSha256Digest();
        try {
            merged = Files.createTempFile("mango-file-merged-", ".upload");
            try (OutputStream output = Files.newOutputStream(merged)) {
                for (FileUploadPartEntity part : parts) {
                    Path partPath = serverChunkPath(session.getId(), part.getPartNumber());
                    Require.isTrue(Files.exists(partPath), FileCode.FILE_UPLOAD_PART_INVALID);
                    try (InputStream input = Files.newInputStream(partPath)) {
                        byte[] buffer = new byte[MERGE_BUFFER_SIZE];
                        int length;
                        while ((length = input.read(buffer)) >= 0) {
                            if (length == 0) {
                                continue;
                            }
                            output.write(buffer, 0, length);
                            if (digest != null) {
                                digest.update(buffer, 0, length);
                            }
                        }
                    }
                }
            }
            try (InputStream input = Files.newInputStream(merged)) {
                fileStorageRouter.putObject(storageConfig,
                        session.getObjectName(),
                        input,
                        Files.size(merged),
                        session.getContentType());
            }
            cleanupServerChunkSession(session.getId());
            return digest == null ? session.getFileHash() : HexFormat.of().formatHex(digest.digest());
        } catch (IOException e) {
            return Require.fail(FileCode.FILE_STORE_FAILED);
        } catch (Exception e) {
            return Require.fail(FileCode.FILE_STORE_FAILED);
        } finally {
            if (merged != null) {
                try {
                    Files.deleteIfExists(merged);
                } catch (IOException ignored) {
                    // 临时文件清理失败不影响主流程结果。
                }
            }
        }
    }

    private MessageDigest newSha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            return Require.fail(FileCode.FILE_READ_FAILED);
        }
    }

    private Path serverChunkPath(Long sessionId, Integer partNumber) {
        return Path.of(System.getProperty("java.io.tmpdir"))
                .resolve("mango-file")
                .resolve("upload-session-" + sessionId)
                .resolve(partNumber + ".part")
                .toAbsolutePath()
                .normalize();
    }

    private void cleanupServerChunkSession(Long sessionId) {
        Path directory = Path.of(System.getProperty("java.io.tmpdir"))
                .resolve("mango-file")
                .resolve("upload-session-" + sessionId)
                .toAbsolutePath()
                .normalize();
        if (!Files.exists(directory)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
            for (Path path : stream) {
                Files.deleteIfExists(path);
            }
            Files.deleteIfExists(directory);
        } catch (IOException ignored) {
            // 临时分片清理失败不影响会话取消或完成结果。
        }
    }

    private Long normalizedStorageConfigId(FileStorageConfigEntity storageConfig) {
        Long storageConfigId = storageConfig.getId();
        if (storageConfigId == null || storageConfigId.longValue() <= 0) {
            return 0L;
        }
        return storageConfigId;
    }

    FileObjectEntity findInstantUploadObject(Long tenantId,
                                                     FileStorageConfigEntity storageConfig,
                                                     String hash,
                                                     Long fileSize,
                                                     FileSettingsVO settings) {
        if (!Boolean.TRUE.equals(settings.getInstantUploadEnabled()) || !StringUtils.hasText(hash) || fileSize == null) {
            return null;
        }
        FileHashMappingEntity mapping = fileHashMappingMapper.selectOne(new LambdaQueryWrapper<FileHashMappingEntity>()
                .eq(FileHashMappingEntity::getScopeType, hashScope(settings).name())
                .eq(FileHashMappingEntity::getTenantId, hashTenantId(tenantId, settings))
                .eq(FileHashMappingEntity::getStorageConfigId, normalizedStorageConfigId(storageConfig))
                .eq(FileHashMappingEntity::getFileHash, hash)
                .eq(FileHashMappingEntity::getFileSize, fileSize)
                .eq(FileHashMappingEntity::getStatus, 1)
                .last("LIMIT 1"));
        if (mapping == null) {
            return null;
        }
        FileObjectEntity fileObject = fileObjectMapper.selectById(mapping.getObjectId());
        if (fileObject == null || !Integer.valueOf(FileObjectStatus.COMPLETED.value()).equals(fileObject.getStatus())) {
            invalidateHashMapping(mapping, fileObject);
            return null;
        }
        if (!isStoredObjectReadable(storageConfig, fileObject)) {
            invalidateHashMapping(mapping, fileObject);
            return null;
        }
        return fileObject;
    }
    private FileObjectEntity findCompletedObject(FileStorageConfigEntity storageConfig,
                                                 String hash,
                                                 Long fileSize) {
        if (!StringUtils.hasText(hash) || fileSize == null) {
            return null;
        }
        FileObjectEntity fileObject = fileObjectMapper.selectOne(new LambdaQueryWrapper<FileObjectEntity>()
                .eq(FileObjectEntity::getStorageConfigId, normalizedStorageConfigId(storageConfig))
                .eq(FileObjectEntity::getBucketName, storageConfig.getBucketName())
                .eq(FileObjectEntity::getFileHash, hash)
                .eq(FileObjectEntity::getFileSize, fileSize)
                .eq(FileObjectEntity::getStatus, FileObjectStatus.COMPLETED.value())
                .last("LIMIT 1"));
        if (fileObject == null || isStoredObjectReadable(storageConfig, fileObject)) {
            return fileObject;
        }
        invalidateFileObject(fileObject);
        return null;
    }
    private FileObjectEntity findObjectForUpdate(FileStorageConfigEntity storageConfig,
                                                 String hash,
                                                 Long fileSize) {
        return fileObjectMapper.selectOne(new LambdaQueryWrapper<FileObjectEntity>()
                .eq(FileObjectEntity::getStorageConfigId, normalizedStorageConfigId(storageConfig))
                .eq(FileObjectEntity::getBucketName, storageConfig.getBucketName())
                .eq(FileObjectEntity::getFileHash, hash)
                .eq(FileObjectEntity::getFileSize, fileSize)
                .last("LIMIT 1 FOR UPDATE"));
    }
    private boolean isStoredObjectReadable(FileStorageConfigEntity storageConfig, FileObjectEntity fileObject) {
        if (fileObject == null || !StringUtils.hasText(fileObject.getObjectName())) {
            return false;
        }
        try {
            FileObject storedObject = fileStorageRouter.getObject(storageConfig, fileObject.getObjectName());
            if (storedObject == null || storedObject.inputStream() == null) {
                return false;
            }
            try (InputStream ignored = storedObject.inputStream()) {
                return Objects.equals(storedObject.contentLength(), fileObject.getFileSize());
            }
        } catch (RuntimeException | IOException ex) {
            log.debug("Hash dedup object is not readable, objectId={}, objectName={}",
                    fileObject.getId(), fileObject.getObjectName(), ex);
            return false;
        }
    }
    private void invalidateHashMapping(FileHashMappingEntity mapping, FileObjectEntity fileObject) {
        mapping.setStatus(0);
        mapping.setUpdatedBy(MangoContextHolder.userId());
        mapping.setUpdatedTime(LocalDateTime.now());
        fileHashMappingMapper.updateById(mapping);
        if (fileObject != null) {
            invalidateFileObject(fileObject);
        }
    }
    private void invalidateFileObject(FileObjectEntity fileObject) {
        fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObjectEntity>()
                .eq(FileObjectEntity::getId, fileObject.getId())
                .set(FileObjectEntity::getStatus, FileObjectStatus.UNREFERENCED.value())
                .set(FileObjectEntity::getUpdatedTime, LocalDateTime.now()));
        disableHashMapping(fileObject.getId());
    }
    private void cleanupRedundantStoredObject(FileStorageConfigEntity storageConfig,
                                              String uploadedObjectName,
                                              FileObjectEntity concurrentObject,
                                              String hash,
                                              Long fileSize) {
        if (!StringUtils.hasText(uploadedObjectName)
                || Objects.equals(uploadedObjectName, concurrentObject.getObjectName())) {
            return;
        }
        try {
            fileStorageRouter.removeObject(storageConfig, uploadedObjectName);
        } catch (RuntimeException ex) {
            log.warn("Failed to clean redundant file object after deduplication conflict, "
                            + "storageConfigId={}, bucket={}, uploadedObjectName={}, retainedObjectName={}, hash={}, size={}",
                    normalizedStorageConfigId(storageConfig),
                    storageConfig.getBucketName(),
                    uploadedObjectName,
                    concurrentObject.getObjectName(),
                    hash,
                    fileSize,
                    ex);
        }
    }
    private void restoreFileObject(FileStorageConfigEntity storageConfig,
                                   FileObjectEntity fileObject,
                                   String objectName,
                                   String contentType) {
        String previousObjectName = fileObject.getObjectName();
        fileObject.setStorageType(storageConfig.getStorageType());
        fileObject.setStorageConfigId(normalizedStorageConfigId(storageConfig));
        fileObject.setBucketName(storageConfig.getBucketName());
        fileObject.setObjectName(objectName);
        fileObject.setContentType(trimToNull(contentType));
        fileObject.setStatus(FileObjectStatus.COMPLETED.value());
        fileObject.setUpdatedBy(MangoContextHolder.userId());
        fileObject.setUpdatedTime(LocalDateTime.now());
        fileObjectMapper.updateById(fileObject);
        cleanupRedundantStoredObject(storageConfig, previousObjectName, fileObject,
                fileObject.getFileHash(), fileObject.getFileSize());
    }
    FileObjectEntity createOrReuseFileObject(Long tenantId,
                                                     FileStorageConfigEntity storageConfig,
                                                     String objectName,
                                                     String hash,
                                                     Long fileSize,
                                                     String contentType,
                                                     Long refCount) {
        FileObjectEntity entity = new FileObjectEntity();
        entity.setTenantId(tenantId);
        entity.setStorageConfigId(normalizedStorageConfigId(storageConfig));
        entity.setStorageType(storageConfig.getStorageType());
        entity.setBucketName(storageConfig.getBucketName());
        entity.setObjectName(objectName);
        entity.setFileHash(hash);
        entity.setFileSize(fileSize);
        entity.setContentType(trimToNull(contentType));
        entity.setStatus(FileObjectStatus.COMPLETED.value());
        entity.setRefCount(Objects.requireNonNullElse(refCount, 0L));
        LocalDateTime now = LocalDateTime.now();
        Long userId = MangoContextHolder.userId();
        entity.setCreatedBy(userId);
        entity.setCreatedTime(now);
        entity.setUpdatedBy(userId);
        entity.setUpdatedTime(now);
        try {
            fileObjectMapper.insert(entity);
            return entity;
        } catch (DuplicateKeyException ex) {
            FileObjectEntity concurrentObject = findObjectForUpdate(storageConfig, hash, fileSize);
            Require.notNull(concurrentObject, FileCode.FILE_STORE_FAILED);
            if (Integer.valueOf(FileObjectStatus.COMPLETED.value()).equals(concurrentObject.getStatus())
                    && isStoredObjectReadable(storageConfig, concurrentObject)) {
                cleanupRedundantStoredObject(storageConfig, objectName, concurrentObject, hash, fileSize);
                return concurrentObject;
            }
            restoreFileObject(storageConfig, concurrentObject, objectName, contentType);
            return concurrentObject;
        }
    }
    void createHashMapping(Long tenantId,
                                   FileStorageConfigEntity storageConfig,
                                   String hash,
                                   Long fileSize,
                                   FileObjectEntity fileObject,
                                   FileSettingsVO settings) {
        if (!Boolean.TRUE.equals(settings.getInstantUploadEnabled()) || !StringUtils.hasText(hash) || fileSize == null) {
            return;
        }
        FileHashMappingEntity existing = findHashMapping(tenantId, storageConfig, hash, fileSize, settings, false);
        if (existing != null) {
            activateHashMapping(existing, fileObject);
            return;
        }
        FileHashMappingEntity mapping = new FileHashMappingEntity();
        mapping.setScopeType(hashScope(settings).name());
        mapping.setTenantId(hashTenantId(tenantId, settings));
        mapping.setStorageConfigId(normalizedStorageConfigId(storageConfig));
        mapping.setFileHash(hash);
        mapping.setFileSize(fileSize);
        mapping.setObjectId(fileObject.getId());
        mapping.setStatus(1);
        LocalDateTime now = LocalDateTime.now();
        Long userId = MangoContextHolder.userId();
        mapping.setCreatedBy(userId);
        mapping.setCreatedTime(now);
        mapping.setUpdatedBy(userId);
        mapping.setUpdatedTime(now);
        try {
            fileHashMappingMapper.insert(mapping);
        } catch (DuplicateKeyException ex) {
            FileHashMappingEntity concurrentMapping = findHashMapping(
                    tenantId, storageConfig, hash, fileSize, settings, true);
            Require.notNull(concurrentMapping, FileCode.FILE_STORE_FAILED);
            activateHashMapping(concurrentMapping, fileObject);
        }
    }

    private FileHashMappingEntity findHashMapping(Long tenantId,
                                                  FileStorageConfigEntity storageConfig,
                                                  String hash,
                                                  Long fileSize,
                                                  FileSettingsVO settings,
                                                  boolean forUpdate) {
        String limit = forUpdate ? "LIMIT 1 FOR UPDATE" : "LIMIT 1";
        return fileHashMappingMapper.selectOne(new LambdaQueryWrapper<FileHashMappingEntity>()
                .eq(FileHashMappingEntity::getScopeType, hashScope(settings).name())
                .eq(FileHashMappingEntity::getTenantId, hashTenantId(tenantId, settings))
                .eq(FileHashMappingEntity::getStorageConfigId, normalizedStorageConfigId(storageConfig))
                .eq(FileHashMappingEntity::getFileHash, hash)
                .eq(FileHashMappingEntity::getFileSize, fileSize)
                .last(limit));
    }

    private void activateHashMapping(FileHashMappingEntity mapping, FileObjectEntity fileObject) {
        if (Objects.equals(mapping.getObjectId(), fileObject.getId()) && Integer.valueOf(1).equals(mapping.getStatus())) {
            return;
        }
        mapping.setObjectId(fileObject.getId());
        mapping.setStatus(1);
        mapping.setUpdatedBy(MangoContextHolder.userId());
        mapping.setUpdatedTime(LocalDateTime.now());
        fileHashMappingMapper.updateById(mapping);
    }

    private FileInstantUploadScope hashScope(FileSettingsVO settings) {
        return FileInstantUploadScope.of(settings.getInstantUploadScope()) == FileInstantUploadScope.GLOBAL
                ? FileInstantUploadScope.GLOBAL : FileInstantUploadScope.TENANT;
    }

    private Long hashTenantId(Long tenantId, FileSettingsVO settings) {
        if (hashScope(settings) == FileInstantUploadScope.GLOBAL) {
            return 0L;
        }
        return tenantId;
    }

    FileRecordEntity createFileRecord(Long tenantId,
                                        Long userId,
                                        FileObjectEntity fileObject,
                                        String fileName,
                                        String fileExt,
                                        Long fileSize,
                                        String contentType,
                                        String fileHash,
                                        String purpose,
                                        String accessLevel,
                                        String bizType,
                                        String bizId,
                                        String bizMeta,
                                        Long directoryId,
                                        FileSettingsVO settings) {
        FileRecordEntity entity = new FileRecordEntity();
        entity.setTenantId(tenantId);
        entity.setBizType(trimToNull(bizType));
        entity.setBizId(trimToNull(bizId));
        entity.setPurpose(trimToNull(purpose));
        entity.setBizMeta(bizMeta);
        entity.setDirectoryId(directoryId);
        entity.setAccessLevel(resolveAccessLevel(accessLevel, settings).name());
        entity.setObjectId(fileObject.getId());
        entity.setStorageType(fileObject.getStorageType());
        entity.setStorageConfigId(fileObject.getStorageConfigId());
        entity.setBucketName(fileObject.getBucketName());
        entity.setObjectName(fileObject.getObjectName());
        entity.setFileName(fileName);
        entity.setFileExt(fileExt);
        entity.setFileSize(fileSize);
        entity.setContentType(trimToNull(contentType));
        entity.setFileHash(fileHash);
        entity.setStatus(FileRecordStatus.COMPLETED.value());
        entity.setArchived(0);
        entity.setCreatedBy(userId);
        entity.setUpdatedBy(userId);
        LocalDateTime now = LocalDateTime.now();
        entity.setCreatedTime(now);
        entity.setUpdatedTime(now);
        return entity;
    }

    void incrementObjectRefCount(Long objectId) {
        Require.notNull(objectId, FileCode.FILE_NOT_FOUND);
        fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObjectEntity>()
                .eq(FileObjectEntity::getId, objectId)
                .setSql("ref_count = ref_count + 1")
                .set(FileObjectEntity::getUpdatedTime, LocalDateTime.now()));
    }

    void decrementObjectRefCount(Long objectId) {
        Require.notNull(objectId, FileCode.FILE_NOT_FOUND);
        fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObjectEntity>()
                .eq(FileObjectEntity::getId, objectId)
                .gt(FileObjectEntity::getRefCount, 0)
                .setSql("ref_count = ref_count - 1")
                .set(FileObjectEntity::getUpdatedTime, LocalDateTime.now()));
    }

    private void markObjectUnreferenced(Long objectId) {
        fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObjectEntity>()
                .eq(FileObjectEntity::getId, objectId)
                .set(FileObjectEntity::getStatus, FileObjectStatus.UNREFERENCED.value())
                .set(FileObjectEntity::getUpdatedTime, LocalDateTime.now()));
    }

    private void markObjectDeleted(Long objectId) {
        fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObjectEntity>()
                .eq(FileObjectEntity::getId, objectId)
                .set(FileObjectEntity::getStatus, FileObjectStatus.DELETED.value())
                .set(FileObjectEntity::getUpdatedTime, LocalDateTime.now()));
    }

    private void disableHashMapping(Long objectId) {
        fileHashMappingMapper.update(null, new LambdaUpdateWrapper<FileHashMappingEntity>()
                .eq(FileHashMappingEntity::getObjectId, objectId)
                .set(FileHashMappingEntity::getStatus, 0)
                .set(FileHashMappingEntity::getUpdatedTime, LocalDateTime.now()));
    }

    private StoredObject resolveStoredObject(FileRecordEntity record) {
        if (record.getObjectId() != null) {
            FileObjectEntity fileObject = fileObjectMapper.selectById(record.getObjectId());
            Require.notNull(fileObject, FileCode.FILE_NOT_FOUND);
            FileStorageConfigEntity storageConfig = storageConfigService.getEnabledConfig(new EnabledFileStorageKey(
                    fileObject.getStorageConfigId(), fileObject.getStorageType(), fileObject.getBucketName()));
            return new StoredObject(fileObject, storageConfig, fileObject.getObjectName());
        }
        FileStorageConfigEntity storageConfig = storageConfigService.getEnabledConfig(new EnabledFileStorageKey(
                record.getStorageConfigId(), record.getStorageType(), record.getBucketName()));
        return new StoredObject(null, storageConfig, record.getObjectName());
    }

    private EnabledFileStorageKey storageQuery(FileUploadSessionEntity session) {
        return new EnabledFileStorageKey(
                session.getStorageConfigId(), session.getStorageType(), session.getBucketName());
    }

    void removePhysicalObjectIfUnreferenced(FileRecordEntity record) {
        StoredObject storedObject = resolveStoredObject(record);
        if (record.getObjectId() != null) {
            Long activeRefs = fileRecordMapper.selectCount(new LambdaQueryWrapper<FileRecordEntity>()
                    .eq(FileRecordEntity::getObjectId, record.getObjectId())
                    .eq(FileRecordEntity::getArchived, 0)
                    .eq(FileRecordEntity::getStatus, FileRecordStatus.COMPLETED.value()));
            if (activeRefs > 0) {
                return;
            }
            markObjectUnreferenced(record.getObjectId());
        } else {
            Long activeRefs = fileRecordMapper.selectCount(new LambdaQueryWrapper<FileRecordEntity>()
                    .eq(FileRecordEntity::getStorageType, record.getStorageType())
                    .eq(FileRecordEntity::getBucketName, record.getBucketName())
                    .eq(FileRecordEntity::getObjectName, record.getObjectName())
                    .eq(record.getStorageConfigId() != null, FileRecordEntity::getStorageConfigId, record.getStorageConfigId())
                    .eq(FileRecordEntity::getArchived, 0)
                    .eq(FileRecordEntity::getStatus, FileRecordStatus.COMPLETED.value()));
            if (activeRefs > 0) {
                return;
            }
        }
        try {
            fileStorageRouter.removeObject(storedObject.storageConfig(), storedObject.objectName());
            if (record.getObjectId() != null) {
                markObjectDeleted(record.getObjectId());
                disableHashMapping(record.getObjectId());
            }
        } catch (Exception e) {
            Require.fail(FileCode.FILE_READ_FAILED);
        }
    }

    private String normalizeObjectPrefix(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String path = value.trim().replace("\\", "/");
        while (path.startsWith("/")) {
            path = path.substring(1);
        }
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        Require.isFalse(path.contains(".."), FileCode.STORAGE_PATH_INVALID);
        return path;
    }

    static String normalizeFileName(String fileName) {
        if (!StringUtils.hasText(fileName)) {
            return "unnamed";
        }
        String normalized = fileName.trim().replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        return slash >= 0 ? normalized.substring(slash + 1) : normalized;
    }

    private String normalizeZipFileName(String fileName) {
        String normalized = normalizeFileName(fileName);
        if (normalized.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            return normalized;
        }
        return normalized + ".zip";
    }

    private String normalizePdfFileName(String fileName) {
        String normalized = normalizeFileName(fileName);
        if (normalized.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            return normalized;
        }
        return normalized + ".pdf";
    }

    static String normalizeZipEntryPath(String value) {
        Require.notBlank(value, FileCode.STORAGE_PATH_INVALID);
        String path = value.trim().replace('\\', '/');
        Require.isFalse(path.isBlank() || path.endsWith("/"), FileCode.STORAGE_PATH_INVALID);
        Require.isFalse(path.startsWith("/") || path.contains("//"), FileCode.STORAGE_PATH_INVALID);
        Require.isFalse(path.length() > 2 && Character.isLetter(path.charAt(0))
                && path.charAt(1) == ':' && path.charAt(2) == '/', FileCode.STORAGE_PATH_INVALID);
        String[] segments = path.split("/");
        for (String segment : segments) {
            Require.isFalse(segment.isBlank()
                    || ".".equals(segment)
                    || "..".equals(segment)
                    || segment.contains(NULL_CHARACTER), FileCode.STORAGE_PATH_INVALID);
        }
        return path;
    }

    static String resolveZipEntryPath(String path, String fileName) {
        if (path == null || !path.contains("${fileName}")) {
            return path;
        }
        return path.replace("${fileName}", normalizeFileName(fileName));
    }

    String fileExt(String fileName) {
        int index = fileName.lastIndexOf('.');
        if (index < 0 || index == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    String normalizeBizMeta(String value) {
        String bizMeta = trimToNull(value);
        if (bizMeta == null) {
            return null;
        }
        Require.isTrue(bizMeta.length() <= BIZ_META_MAX_LENGTH, FileCode.STORAGE_SETTINGS_INVALID);
        try {
            objectMapper.readTree(bizMeta);
            return bizMeta;
        } catch (Exception e) {
            return Require.fail(FileCode.STORAGE_SETTINGS_INVALID);
        }
    }

    FileRecordVO toVO(FileRecordEntity entity) {
        FileRecordVO vo = new FileRecordVO();
        vo.setId(entity.getId());
        vo.setTenantId(entity.getTenantIdAsLong());
        vo.setBizType(entity.getBizType());
        vo.setBizId(entity.getBizId());
        vo.setPurpose(entity.getPurpose());
        vo.setBizMeta(entity.getBizMeta());
        vo.setDirectoryId(entity.getDirectoryId());
        vo.setDirectoryName(directoryName(entity.getDirectoryId()));
        vo.setAccessLevel(entity.getAccessLevel());
        vo.setObjectId(entity.getObjectId());
        vo.setStorageType(entity.getStorageType());
        vo.setStorageConfigId(entity.getStorageConfigId());
        vo.setBucketName(entity.getBucketName());
        vo.setObjectName(entity.getObjectName());
        vo.setFileName(entity.getFileName());
        vo.setFileExt(entity.getFileExt());
        vo.setFileSize(entity.getFileSize());
        vo.setContentType(entity.getContentType());
        vo.setFileHash(entity.getFileHash());
        vo.setStatus(entity.getStatus());
        vo.setArchived(entity.getArchived());
        vo.setCreatedBy(entity.getCreatedBy());
        vo.setCreatedTime(entity.getCreatedTime());
        vo.setUpdatedTime(entity.getUpdatedTime());
        fillDirectAccess(vo, entity, settingsService.current());
        vo.setPublicUrl(fileAccessUrlAssembler.publicUrl(filePublicUrlTokenCodec.issue(
                entity.getId(), entity.getTenantIdAsLong(), Instant.now())));
        return vo;
    }

    private record StoredObject(FileObjectEntity fileObject, FileStorageConfigEntity storageConfig, String objectName) {
    }

    private String directoryName(Long directoryId) {
        if (directoryId == null || directoryId <= 0) {
            return "根目录";
        }
        FileDirectoryEntity directory = fileDirectoryMapper.selectById(directoryId);
        if (directory == null) {
            return "";
        }
        return directory.getDirectoryName();
    }
}
