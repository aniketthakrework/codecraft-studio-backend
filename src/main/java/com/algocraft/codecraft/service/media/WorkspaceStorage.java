package com.algocraft.codecraft.service.media;

import com.algocraft.codecraft.config.CodecraftProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Generated media on the local filesystem, under {@code WORKSPACE_PATH}. Paths stored in the
 * database are relative to the workspace root. File changes follow the surrounding transaction:
 * a written file is removed if the transaction rolls back, and deletions happen only after commit.
 */
@Service
public class WorkspaceStorage {

  private static final Logger log = LoggerFactory.getLogger(WorkspaceStorage.class);

  private final Path root;

  public WorkspaceStorage(CodecraftProperties properties) {
    this.root = properties.workspacePath().toAbsolutePath().normalize();
  }

  /** {@code projects/<projectId>/<folder>/<fileName>} with forward slashes. */
  public static String projectPath(UUID projectId, String folder, String fileName) {
    return "projects/" + projectId + "/" + folder + "/" + fileName;
  }

  /** Writes atomically (temp file + move). Returns the size in bytes. */
  public long write(String relativePath, byte[] content) {
    Path target = resolve(relativePath);
    try {
      Files.createDirectories(target.getParent());
      Path temp = Files.createTempFile(target.getParent(), ".part-", ".tmp");
      Files.write(temp, content);
      Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot write " + relativePath, e);
    }
    onRollback(() -> deleteQuietly(relativePath));
    return content.length;
  }

  /**
   * Moves a file produced elsewhere in the workspace (e.g. a render) to its final place. Large
   * files never pass through memory. Returns the size in bytes.
   */
  public long moveIn(Path source, String relativePath) {
    Path target = resolve(relativePath);
    try {
      Files.createDirectories(target.getParent());
      Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      onRollback(() -> deleteQuietly(relativePath));
      return Files.size(target);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot move " + source + " to " + relativePath, e);
    }
  }

  /** A fresh scratch folder inside the project's folder (same disk as the final files). */
  public Path scratchDir(UUID projectId, String name) {
    Path dir = resolve(projectPath(projectId, "renders", name));
    try {
      deleteTree(dir);
      return Files.createDirectories(dir);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot create " + dir, e);
    }
  }

  /** Removes a scratch folder and everything in it; never fails. */
  public void deleteTree(Path dir) {
    if (dir == null || !Files.exists(dir) || !dir.normalize().startsWith(root)) {
      return;
    }
    try (var paths = Files.walk(dir)) {
      paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
    } catch (IOException e) {
      log.warn("Could not clean up {}: {}", dir, e.getMessage());
    }
  }

  /** Deletes the file once the current transaction commits (immediately without one). */
  public void deleteAfterCommit(String relativePath) {
    if (relativePath == null) {
      return;
    }
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              deleteQuietly(relativePath);
            }
          });
    } else {
      deleteQuietly(relativePath);
    }
  }

  /** Absolute path of a stored file; refuses anything outside the workspace. */
  public Path resolve(String relativePath) {
    Path path = root.resolve(relativePath).normalize();
    if (!path.startsWith(root)) {
      throw new IllegalArgumentException("Path escapes the workspace: " + relativePath);
    }
    return path;
  }

  public boolean exists(String relativePath) {
    return Files.isRegularFile(resolve(relativePath));
  }

  private void onRollback(Runnable action) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            if (status == STATUS_ROLLED_BACK) {
              action.run();
            }
          }
        });
  }

  private void deleteQuietly(String relativePath) {
    try {
      Files.deleteIfExists(resolve(relativePath));
    } catch (IOException | IllegalArgumentException e) {
      log.warn("Could not delete {}: {}", relativePath, e.getMessage());
    }
  }
}
