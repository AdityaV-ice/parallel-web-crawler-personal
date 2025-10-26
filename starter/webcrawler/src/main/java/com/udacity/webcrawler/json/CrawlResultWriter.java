package com.udacity.webcrawler.json;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;

/**
 * Utility class to write a {@link CrawlResult} to file.
 */
public final class CrawlResultWriter {
  private final CrawlResult result;

  /**
   * Creates a new {@link CrawlResultWriter} that will write the given {@link CrawlResult}.
   */
  public CrawlResultWriter(CrawlResult result) {
    this.result = Objects.requireNonNull(result);
  }

  /**
   * Formats the {@link CrawlResult} as JSON and writes it to the given {@link Path}.
   *
   * <p>If a file already exists at the path, the existing file will be replaced (truncated) with
   * the new JSON content.
   *
   * @param path the file path where the crawl result data should be written.
   */
  public void write(Path path) {
    Objects.requireNonNull(path);
    try (Writer writer = Files.newBufferedWriter(
        path,
        StandardCharsets.UTF_8,
        StandardOpenOption.CREATE,
        StandardOpenOption.TRUNCATE_EXISTING)) {
      write(writer);
    } catch (IOException e) {
      throw new UncheckedIOException("Failed to write CrawlResult to " + path, e);
    }
  }

  /**
   * Formats the {@link CrawlResult} as JSON and writes it to the given {@link Writer}.
   *
   * <p>The provided Writer is NOT closed by this method (the caller owns it).
   *
   * @param writer the destination where the crawl result data should be written.
   */
  public void write(Writer writer) {
    Objects.requireNonNull(writer);

    ObjectMapper mapper = new ObjectMapper();
    // Prevent Jackson from closing the writer; caller (or the try-with-resources above) closes it.
    mapper.disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);

    try {
      mapper.writeValue(writer, result);
    } catch (IOException e) {
      throw new UncheckedIOException("Failed to serialize CrawlResult to JSON", e);
    }
  }
}
