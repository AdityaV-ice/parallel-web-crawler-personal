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
    // Handle Object methods (equals, hashCode, toString) — never profile them
    if (method.getDeclaringClass() == Object.class) {
      try {
        return method.invoke(delegate, args);
      } catch (InvocationTargetException e) {
        throw e.getCause();
      } catch (IllegalAccessException e) {
        // ✅ Wrap in RuntimeException to prevent UndeclaredThrowableException
        throw new RuntimeException(e);
      }
    }

    boolean profiled = method.isAnnotationPresent(Profiled.class);
    Instant start = null;

    if (profiled) {
      start = clock.instant();
    }

    try {
      Object result = method.invoke(delegate, args);
      if (profiled) {
        Duration duration = Duration.between(start, clock.instant());
        // ✅ Record using delegate class (Impl#method)
        state.record(delegate.getClass(), method, duration);
      }
      return result;

    } catch (InvocationTargetException e) {
      if (profiled && start != null) {
        Duration duration = Duration.between(start, clock.instant());
        state.record(delegate.getClass(), method, duration);
      }
      // ✅ Rethrow the original cause of the invocation
      throw e.getCause();

    } catch (IllegalAccessException e) {
      if (profiled && start != null) {
        Duration duration = Duration.between(start, clock.instant());
        state.record(delegate.getClass(), method, duration);
      }
      // ✅ Convert to unchecked exception (prevents UndeclaredThrowableException)
      throw new RuntimeException(e);

    } catch (Throwable t) {
      if (profiled && start != null) {
        Duration duration = Duration.between(start, clock.instant());
        state.record(delegate.getClass(), method, duration);
      }
      throw t;
    }
  }
}
