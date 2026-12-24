package io.github.nicolasgoyon.cartofold.gametest;

import io.github.nicolasgoyon.cartofold.Cartofold;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Registers the GameTests of the test classes: each method with {@link GameTest} gives a test function and a test
 * instance. The name of a test is {@code cartofold:<class>/<method>}, in snake case.
 */
@EventBusSubscriber(modid = Cartofold.MOD_ID)
public final class GameTests {
    /** The classes with GameTests. */
    private static final List<Class<?>> CLASSES = List.of(ApiExamples.class, BannerGameTests.class,
            EntityGameTests.class, ExplorationGameTests.class, LayerGameTests.class, MapShareGameTests.class,
            PaperWaypointGameTests.class, SpyglassMapGameTests.class, StartupGameTests.class,
            SurveyMapGameTests.class, SurveyMapTableGameTests.class, SurveyMapUseGameTests.class,
            WaypointGameTests.class);
    /** The structure of all the tests. */
    private static final Identifier STRUCTURE = Identifier.fromNamespaceAndPath(Cartofold.MOD_ID, "empty");

    private GameTests() {
    }

    /** A test method with its name. */
    private record Test(Identifier id, Method method, GameTest settings) {
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, helper -> {
            for (Test test : tests()) {
                helper.register(test.id(), function(test.method()));
            }
        });
    }

    @SubscribeEvent
    public static void onRegisterGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(Cartofold.MOD_ID, "default"),
                new TestEnvironmentDefinition.AllOf(List.of()));
        for (Test test : tests()) {
            event.registerTest(test.id(), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, test.id()),
                    new TestData<>(environment, STRUCTURE, test.settings().timeoutTicks(), 0, true)));
        }
    }

    /** The test methods of all the classes, in a stable order. */
    private static List<Test> tests() {
        List<Test> tests = new ArrayList<>();
        for (Class<?> type : CLASSES) {
            for (Method method : type.getDeclaredMethods()) {
                GameTest settings = method.getAnnotation(GameTest.class);
                if (settings == null) {
                    continue;
                }
                if (!Modifier.isStatic(method.getModifiers()) || method.getParameterCount() != 1
                        || method.getParameterTypes()[0] != GameTestHelper.class) {
                    throw new IllegalStateException("A GameTest must be static with one GameTestHelper: " + method);
                }
                tests.add(new Test(Identifier.fromNamespaceAndPath(Cartofold.MOD_ID,
                        snake(type.getSimpleName()) + "/" + snake(method.getName())), method, settings));
            }
        }
        tests.sort(Comparator.comparing(test -> test.id().toString()));
        return tests;
    }

    private static Consumer<GameTestHelper> function(Method method) {
        return helper -> {
            try {
                method.invoke(null, helper);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw new IllegalStateException(e.getCause());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        };
    }

    /** A name in camel case to snake case, for example {@code modIsLoaded} to {@code mod_is_loaded}. */
    private static String snake(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }
}
