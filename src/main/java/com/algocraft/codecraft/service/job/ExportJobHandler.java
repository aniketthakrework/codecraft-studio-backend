package com.algocraft.codecraft.service.job;

import com.algocraft.codecraft.exception.NonRetryableException;
import com.algocraft.codecraft.model.ExportPackage;
import com.algocraft.codecraft.model.enums.JobType;
import com.algocraft.codecraft.service.ExportService;
import com.algocraft.codecraft.service.ExportService.ExportInput;
import com.algocraft.codecraft.service.media.WorkspaceStorage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes the export folder: copies of the video, thumbnail and subtitles plus the text and JSON
 * files for a manual YouTube upload. A half-written folder is removed if anything fails.
 */
@Component
public class ExportJobHandler implements JobHandler {

  private final ExportService exports;
  private final WorkspaceStorage storage;
  private final JsonMapper json;

  public ExportJobHandler(ExportService exports, WorkspaceStorage storage, JsonMapper json) {
    this.exports = exports;
    this.storage = storage;
    this.json = json;
  }

  @Override
  public JobType type() {
    return JobType.EXPORT_PACKAGE;
  }

  @Override
  public Map<String, Object> handle(JobContext context) {
    if (context.projectId() == null) {
      throw new NonRetryableException("Export job has no project");
    }
    context.progress(5, "Checking the package contents");
    ExportInput in = exports.beginExport(context.projectId());
    Path folder = storage.resolve(in.folder());
    boolean done = false;
    try {
      Files.createDirectories(folder);
      context.progress(15, "Copying the video");
      copy(in.video(), folder.resolve("final-video.mp4"));
      if (context.isCancelRequested()) {
        return Map.of("cancelled", true);
      }
      context.progress(80, "Writing thumbnail, subtitles and metadata");
      copy(in.thumbnail(), folder.resolve("thumbnail.png"));
      copy(in.subtitles(), folder.resolve("subtitles.srt"));
      write(folder.resolve("title.txt"), in.text().title() + "\n");
      write(folder.resolve("description.txt"), in.text().description() + "\n");
      // YouTube's tag box takes comma-separated values.
      write(folder.resolve("tags.txt"), String.join(", ", in.text().tags()) + "\n");
      write(
          folder.resolve("production-metadata.json"),
          json.writerWithDefaultPrettyPrinter().writeValueAsString(in.productionMetadata()) + "\n");

      List<ExportPackage.ExportFile> files = new ArrayList<>();
      for (String name : ExportService.FILE_NAMES) {
        files.add(new ExportPackage.ExportFile(name, Files.size(folder.resolve(name))));
      }
      exports.saveExport(context.projectId(), context.jobId(), in.folder(), files);
      done = true;

      Map<String, Object> out = new LinkedHashMap<>();
      out.put("folder", folder.toString());
      out.put("files", files.size());
      out.put("bytes", files.stream().mapToLong(ExportPackage.ExportFile::size).sum());
      return out;
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot write the export package", e);
    } finally {
      if (!done) {
        storage.deleteTree(folder);
      }
    }
  }

  private static void copy(Path from, Path to) throws IOException {
    Path temp = to.resolveSibling(to.getFileName() + ".part");
    Files.copy(from, temp, StandardCopyOption.REPLACE_EXISTING);
    Files.move(temp, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
  }

  private static void write(Path file, String text) throws IOException {
    Files.writeString(file, text, StandardCharsets.UTF_8);
  }
}
