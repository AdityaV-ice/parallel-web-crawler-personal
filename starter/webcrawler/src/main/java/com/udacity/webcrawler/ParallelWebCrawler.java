package com.udacity.webcrawler;

import com.udacity.webcrawler.json.CrawlResult;
import com.udacity.webcrawler.parser.PageParser;
import com.udacity.webcrawler.parser.PageParserFactory;

import javax.inject.Inject;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.RecursiveAction;
import java.util.concurrent.atomic.LongAdder;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A concrete implementation of {@link WebCrawler} that runs multiple threads on a
 * {@link ForkJoinPool} to fetch and process multiple web pages in parallel.
 */
final class ParallelWebCrawler implements WebCrawler {
  private final Clock clock;
  private final Duration timeout;
  private final int popularWordCount;
  private final ForkJoinPool pool;

  @Inject
  private PageParserFactory parserFactory;

  @Inject
  @MaxDepth
  private int maxDepth;

  @Inject
  @IgnoredUrls
  private List<Pattern> ignoredUrls = Collections.emptyList();

  @Inject
  ParallelWebCrawler(
      Clock clock,
      @Timeout Duration timeout,
      @PopularWordCount int popularWordCount,
      @TargetParallelism int threadCount) {
    this.clock = clock;
    this.timeout = timeout;
    this.popularWordCount = popularWordCount;
    this.pool = new ForkJoinPool(Math.min(threadCount, getMaxParallelism()));
  }

  @Override
  public CrawlResult crawl(List<String> startingUrls) {
    final Set<String> visited = ConcurrentHashMap.newKeySet();
    final ConcurrentMap<String, LongAdder> wordCounts = new ConcurrentHashMap<>();
    final Instant deadline = clock.instant().plus(timeout);

    // helper to check ignored patterns
    final java.util.function.Predicate<String> isIgnored = url -> {
      if (url == null) return false;
      for (Pattern p : ignoredUrls) {
        if (p.matcher(url).matches()) return true;
      }
      return false;
    };

    // Inner recursive action
    class CrawlAction extends RecursiveAction {
      private final String url;
      private final int depth;

      CrawlAction(String url, int depth) {
        this.url = url;
        this.depth = depth;
      }

      @Override
      protected void compute() {
        // 1) Stop on timeout
        if (clock.instant().isAfter(deadline)) return;

        // 2) Respect maxDepth: do nothing if depth >= maxDepth
        if (depth >= maxDepth) return;

        // 3) Respect ignored URLs
        if (isIgnored.test(url)) return;

        // 4) Atomically mark visited; if already visited, skip
        boolean firstVisit = visited.add(url);
        if (!firstVisit) return;

        // 5) Parse the page (treat parse errors as a visited page with no results)
        PageParser.Result result;
        try {
          PageParser parser = parserFactory.get(url);
          result = parser.parse();
        } catch (Exception e) {
          return;
        }

        // 6) Merge page word counts into global counts
        if (result.getWordCounts() != null) {
          result.getWordCounts().forEach((word, count) -> {
            LongAdder adder = wordCounts.computeIfAbsent(word, k -> new LongAdder());
            adder.add(count);
          });
        }

        // 7) If next depth would exceed maxDepth, don't spawn children
        int nextDepth = depth + 1;
        if (nextDepth >= maxDepth) {
          return;
        }

        // 8) Spawn subtasks for links that are not ignored
        List<CrawlAction> subtasks = new ArrayList<>();
        for (String link : result.getLinks()) {
          if (!isIgnored.test(link)) {
            subtasks.add(new CrawlAction(link, nextDepth));
          }
        }

        if (!subtasks.isEmpty()) {
          List<ForkJoinTask<?>> futures = subtasks.stream()
              .map(pool::submit)
              .collect(Collectors.toList());
          for (ForkJoinTask<?> f : futures) f.join();
        }
      }
    }

    // Submit only starting URLs that are not ignored and respect depth semantics
    List<ForkJoinTask<?>> roots = startingUrls.stream()
        .filter(url -> !isIgnored.test(url))
        .map(url -> pool.submit(new CrawlAction(url, 0)))
        .collect(Collectors.toList());

    for (ForkJoinTask<?> r : roots) r.join();

    // Convert LongAdder map -> sorted LinkedHashMap with top-N per rules
    Map<String, Integer> finalCounts = wordCounts.entrySet().stream()
        .map(e -> Map.entry(e.getKey(), e.getValue().intValue()))
        .sorted((e1, e2) -> {
          int freqCmp = Integer.compare(e2.getValue(), e1.getValue()); // desc
          if (freqCmp != 0) return freqCmp;
          int lenCmp = Integer.compare(e2.getKey().length(), e1.getKey().length()); // longer first
          if (lenCmp != 0) return lenCmp;
          return e1.getKey().compareTo(e2.getKey()); // ascii-alpha asc
        })
        .limit(popularWordCount)
        .collect(Collectors.toMap(
            Map.Entry::getKey,
            Map.Entry::getValue,
            (a, b) -> a,
            LinkedHashMap::new));

    return new CrawlResult.Builder()
        .setWordCounts(finalCounts)
        .setUrlsVisited(visited.size())
        .build();
  }

  @Override
  public int getMaxParallelism() {
    return Runtime.getRuntime().availableProcessors();
  }
}
