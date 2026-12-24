package io.github.nicolasgoyon.cartofold.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A GameTest: a public static method of a test class with one {@link net.minecraft.gametest.framework.GameTestHelper}
 * parameter. The test runs in the structure {@code cartofold:empty}. {@link GameTests} registers the tests.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface GameTest {
    /** The number of ticks before the test fails. */
    int timeoutTicks();
}
