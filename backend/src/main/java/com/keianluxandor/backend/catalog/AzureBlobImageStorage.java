package com.keianluxandor.backend.catalog;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.azure.core.util.BinaryData;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.blob.models.BlobHttpHeaders;

// Product photos in an Azure Blob Storage container.
// Settings: app.media.azure.connection-string, app.media.azure.container,
// and optionally app.media.public-base-url (an Azure CDN / Front Door address in front of the container).
// The container must allow anonymous read of blobs, or sit behind a CDN that can read it.
@Component
public class AzureBlobImageStorage implements ImageStorage {

    private static final Logger log = LoggerFactory.getLogger(AzureBlobImageStorage.class);

    private final String connectionString;
    private final String containerName;
    private final String publicBaseUrl;
    private volatile BlobContainerClient container;

    public AzureBlobImageStorage(@Value("${app.media.azure.connection-string:}") String connectionString,
                                 @Value("${app.media.azure.container:product-images}") String containerName,
                                 @Value("${app.media.public-base-url:}") String publicBaseUrl) {
        this.connectionString = connectionString.trim();
        this.containerName = containerName.trim();
        this.publicBaseUrl = stripSlash(publicBaseUrl.trim());
        if (!isConfigured()) {
            log.warn("Azure Blob Storage is not set: admin photo uploads are switched off.");
        }
    }

    @Override
    public boolean isConfigured() {
        return !connectionString.isBlank() && !containerName.isBlank();
    }

    @Override
    public String upload(String name, byte[] data, String contentType) {
        BlobClient blob = container().getBlobClient(name);
        blob.upload(BinaryData.fromBytes(data), true);
        // Photos never change under the same name (each upload gets a new name), so browsers can keep them for a year
        blob.setHttpHeaders(new BlobHttpHeaders()
                .setContentType(contentType)
                .setCacheControl("public, max-age=31536000, immutable"));
        return publicBaseUrl.isBlank() ? blob.getBlobUrl() : publicBaseUrl + "/" + name;
    }

    @Override
    public void delete(String url) {
        String name = nameOf(url);
        if (name == null) {
            return;
        }
        try {
            container().getBlobClient(name).deleteIfExists();
        } catch (RuntimeException e) {
            // The photo row is removed anyway; an orphan file costs only storage
            log.warn("Could not delete photo {} from Azure: {}", name, e.getMessage());
        }
    }

    // The blob name inside our container, or null when the URL isn't one of ours
    private String nameOf(String url) {
        if (url == null || !isConfigured()) {
            return null;
        }
        if (!publicBaseUrl.isBlank() && url.startsWith(publicBaseUrl + "/")) {
            return url.substring(publicBaseUrl.length() + 1);
        }
        String containerUrl = stripSlash(container().getBlobContainerUrl());
        if (url.startsWith(containerUrl + "/")) {
            return url.substring(containerUrl.length() + 1);
        }
        return null;
    }

    private BlobContainerClient container() {
        BlobContainerClient current = container;
        if (current == null) {
            synchronized (this) {
                if (container == null) {
                    container = new BlobServiceClientBuilder()
                            .connectionString(connectionString)
                            .buildClient()
                            .getBlobContainerClient(containerName);
                }
                current = container;
            }
        }
        return current;
    }

    private static String stripSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
