package com.udacity.webcrawler.profiler;

import javax.inject.Inject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.Objects;

import static java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME;

/**
 * Concrete implementation of the {@link Profiler}.
 */
final class ProfilerImpl implements Profiler {

  private final Clock clock;
  private final ProfilingState state = new ProfilingState();
  private final ZonedDateTime startTime;

  @Inject
  ProfilerImpl(Clock clock) {
    this.clock = Objects.requireNonNull(clock);
    this.startTime = ZonedDateTime.now(clock);
  }

  @Override
  public <T> T wrap(Class<T> klass, T delegate) {
    Objects.requireNonNull(klass);
    Objects.requireNonNull(delegate);

    // Must wrap only interfaces
    if (!klass.isInterface()) {
      throw new IllegalArgumentException("Can only profile interfaces: " + klass);
    }
    if (!klass.isInstance(delegate)) {
      throw new IllegalArgumentException("Delegate does not implement " + klass);
    }

    // The interface must contain at least one @Profiled method
    boolean hasProfiled = false;
    for (Method m : klass.getMethods()) {
      if (m.isAnnotationPresent(Profiled.class)) {
        hasProfiled = true;
        break;
      }
    }
    if (!hasProfiled) {
      throw new IllegalArgumentException("Interface " + klass + " has no @Profiled methods");
    }

    var handler = new ProfilingMethodInterceptor(clock, state, delegate);
    Object proxy = Proxy.newProxyInstance(
        klass.getClassLoader(),
        new Class<?>[]{klass},
        handler
    );

    @SuppressWarnings("unchecked")
    T typed = (T) proxy;
    return typed;
  }

  @Override
  public void writeData(Path path) {
    Objects.requireNonNull(path);
    try (Writer w = Files.newBufferedWriter(
        path,
        StandardCharsets.UTF_8,
        StandardOpenOption.CREATE,
        StandardOpenOption.APPEND)) {
      writeData(w);
    } catch (IOException e) {
      throw new UncheckedIOException("Failed to write profiling data to " + path, e);
    }
  }

  @Override
  public void writeData(Writer writer) throws IOException {
    writer.write("Run at " + RFC_1123_DATE_TIME.format(startTime));
    writer.write(System.lineSeparator());
    state.write(writer);
    writer.write(System.lineSeparator());
  }
}
