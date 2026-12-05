package com.wikmind.common.storage;

import com.wikmind.common.storage.dto.StorageDownload;
import com.wikmind.common.storage.dto.StorageMetadata;
import com.wikmind.common.storage.dto.StorageObject;
import com.wikmind.common.storage.dto.StorageUpload;

import java.util.List;

public interface ObjectStorageService {
    StorageObject upload(StorageUpload upload);

    StorageDownload download(String key);

    void delete(String key);

    boolean exists(String key);

    StorageMetadata metadata(String key);

    List<StorageObject> list(String prefix);
}
