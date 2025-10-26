package com.udacity.webcrawler.profiler;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * A method interceptor that checks whether {@link Method}s are annotated with the {@link Profiled}
 * annotation. If they are, the method interceptor records how long the method invocation took.
 */
final class ProfilingMethodInterceptor implements InvocationHandler {

  private final Clock clock;
  private final ProfilingState state;
  private final Object delegate;

  ProfilingMethodInterceptor(Clock clock, ProfilingState state, Object delegate) {
    this.clock = Objects.requireNonNull(clock);
    this.state = Objects.requireNonNull(state);
    this.delegate = Objects.requireNonNull(delegate);
  }

  @Override
  public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
    // Always delegate Object methods to the real object
    if (method.getDeclaringClass() == Object.class) {
      try {
        return method.invoke(delegate, args);
      } catch (InvocationTargetException e) {
        throw e.getCause();
      }
    }

    boolean profiled = method.isAnnotationPresent(Profiled.class);
    if (!profiled) {
      // Not profiled: just delegate
      try {
        return method.invoke(delegate, args);
      } catch (InvocationTargetException e) {
        throw e.getCause();
      }
    }

    // Profiled: measure duration (even if the call throws)
    Instant start = clock.instant();
    try {
      Object ret = method.invoke(delegate, args);
      Duration d = Duration.between(start, clock.instant());
      // Record using the concrete class of the delegate (tests expect Impl#method)
      state.record(delegate.getClass(), method, d);
      return ret;
    } catch (InvocationTargetException e) {
      Duration d = Duration.between(start, clock.instant());
      state.record(delegate.getClass(), method, d);
      throw e.getCause();
    } catch (Throwable t) {
      Duration d = Duration.between(start, clock.instant());
      state.record(delegate.getClass(), method, d);
      throw t;
    }
  }
}
