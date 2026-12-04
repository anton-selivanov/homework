package com.homework.service.storage;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Service for handling file persistence. Abstracts the underlying storage mechanism
 * (Local Disk, S3, etc.)
 */
public interface FileStorageService {

	/**
	 * Stores a file by streaming its content to disk and returns its accessible URL. The
	 * provided stream is consumed and closed by the service.
	 * @param fileContent The content of the file, streamed (not buffered fully in
	 * memory).
	 * @param originalFilename The original name of the file (used only for its
	 * extension).
	 * @return The relative URL path to the stored file.
	 * @throws IOException if storage fails.
	 */
	String store(InputStream fileContent, String originalFilename) throws IOException;

	/**
	 * Deletes a file from storage.
	 * @param fileUrl The relative URL path of the file to delete.
	 * @return true if deleted successfully, false otherwise.
	 */
	boolean delete(String fileUrl);

	/**
	 * Reports whether a stored file exists on disk.
	 * @param fileUrl The relative URL path of the file.
	 * @return true if the file is present, false otherwise.
	 */
	boolean exists(String fileUrl);

	/**
	 * Lists the file names (basenames) currently stored in the upload directory.
	 * @return the stored file names, or an empty list if the directory is absent.
	 */
	List<String> listStoredFileNames();

}
