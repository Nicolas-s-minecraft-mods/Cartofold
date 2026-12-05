package io.github.nicolasgoyon.cartofold.client;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import javax.annotation.Nullable;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

/**
 * The settings screens of Cartofold: the settings screen of NeoForge, with one change. When a section opens with the
 * keyboard, the first focus goes to the last button of the footer (Done), and not to the first row. The game shows the
 * tooltip of the focused widget below the widget. Thus a tooltip of the first row covers the next rows.
 */
public final class SettingsScreens {
    private SettingsScreens() {
    }

    /** The settings screen of the mod, with {@code parent} as the screen to go back to. */
    public static Screen create(ModContainer container, Screen parent) {
        return new ConfigurationScreen(container, parent,
                (screen, type, config, title) -> new Section(screen, type, config, title));
    }

    /** A section of the settings. Its sub-sections are also of this class. */
    private static final class Section extends ConfigurationScreen.ConfigurationSectionScreen {
        Section(Screen parent, ModConfig.Type type, ModConfig modConfig, Component title) {
            super(parent, type, modConfig, title);
        }

        // The constructor of NeoForge takes the map of the specifications, as in its own sections.
        @SuppressWarnings("deprecation")
        Section(Context parentContext, Screen parent, UnmodifiableConfig specs, String key,
                UnmodifiableConfig values, Component title) {
            super(parentContext, parent, specs.valueMap(), key, values.entrySet(), title);
        }

        @Override
        protected void setInitialFocus() {
            if (minecraft == null || !minecraft.getLastInputType().isKeyboard()) {
                return;
            }
            AbstractWidget[] last = new AbstractWidget[1];
            layout.visitWidgets(widget -> last[0] = widget);
            if (last[0] != null) {
                setInitialFocus(last[0]);
            }
        }

        @Override
        @Nullable
        protected Element createSection(String key, UnmodifiableConfig subconfig, UnmodifiableConfig subsection) {
            Element element = super.createSection(key, subconfig, subsection);
            if (element == null || element.widget() == null) {
                return element;
            }
            Button button = Button.builder(element.widget().getMessage(), pressed -> {
                if (minecraft != null) {
                    minecraft.setScreen(sectionCache.computeIfAbsent(key, k -> new Section(context, this, subconfig,
                            key, subsection, Component.translatable(getTranslationKey(key))).rebuild()));
                }
            }).tooltip(element.tooltip() == null ? null : Tooltip.create(element.tooltip()))
                    .width(element.widget().getWidth()).build();
            return new Element(element.name(), element.tooltip(), button, element.undoable());
        }
    }
}
