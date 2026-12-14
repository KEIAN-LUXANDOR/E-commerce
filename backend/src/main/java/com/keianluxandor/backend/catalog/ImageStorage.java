package com.keianluxandor.backend.catalog;

// Where product photos are kept. The Azure Blob Storage version is AzureBlobImageStorage.
public interface ImageStorage {

    boolean isConfigured();

    // Saves the file under this name (e.g. "products/<id>/<uuid>.jpg") and returns its public URL
    String upload(String name, byte[] data, String contentType);

    // Deletes a file saved by upload(). URLs from elsewhere (e.g. old /images/ files) are left alone.
    void delete(String url);
}
