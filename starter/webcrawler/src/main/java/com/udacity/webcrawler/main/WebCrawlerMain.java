package com.udacity.webcrawler.main;

import com.google.inject.Guice;
import com.udacity.webcrawler.WebCrawler;
import com.udacity.webcrawler.WebCrawlerModule;
import com.udacity.webcrawler.json.ConfigurationLoader;
import com.udacity.webcrawler.json.CrawlResult;
import com.udacity.webcrawler.json.CrawlResultWriter;
import com.udacity.webcrawler.json.CrawlerConfiguration;
import com.udacity.webcrawler.profiler.Profiler;
import com.udacity.webcrawler.profiler.ProfilerModule;

import javax.inject.Inject;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.file.Path;
import java.util.Objects;

public final class WebCrawlerMain {

  private final CrawlerConfiguration config;

  private WebCrawlerMain(CrawlerConfiguration config) {
    this.config = Objects.requireNonNull(config);
  }

  @Inject
  private WebCrawler crawler;

  @Inject
  private Profiler profiler;

  private void run() throws Exception {
    Guice.createInjector(new WebCrawlerModule(config), new ProfilerModule()).injectMembers(this);

    CrawlResult result = crawler.crawl(config.getStartPages());
    CrawlResultWriter resultWriter = new CrawlResultWriter(result);

    // --- TODO #1: Write the crawl results to a JSON file (or System.out if the file name is empty) ---
    String resultPath = config.getResultPath();
    if (resultPath == null || resultPath.isBlank()) {
      // Write to standard output. Do NOT close System.out — so don't close this writer.
      Writer writer = new OutputStreamWriter(System.out);
      resultWriter.write(writer);
      // Ensure output is flushed so it appears immediately in the terminal.
      writer.flush();
    } else {
      // Write to the specified path (will replace any existing file)
      Path outputPath = Path.of(resultPath);
      resultWriter.write(outputPath);
    }

    // TODO: Write the profile data to a text file (or System.out if the file name is empty)
    String profilePath = config.getProfileOutputPath();
    if (profilePath == null || profilePath.isBlank()) {
      Writer pw = new OutputStreamWriter(System.out);
      profiler.writeData(pw);
      pw.flush();
    } else {
      Path p = Path.of(profilePath);
      profiler.writeData(p);
    }
  }

  public static void main(String[] args) throws Exception {
    if (args.length != 1) {
      System.out.println("Usage: WebCrawlerMain [starting-url]");
      return;
    }

    CrawlerConfiguration config = new ConfigurationLoader(Path.of(args[0])).load();
    new WebCrawlerMain(config).run();
  }
}
