package community.propwash.brightness;

import de.lardtom.propwash.ui.client.config.ConfigTab;
import de.lardtom.propwash.ui.client.config.StepSlider;
import de.lardtom.propwash.ui.client.theme.Metrics;
import de.lardtom.propwash.ui.client.theme.Palette;
import de.lardtom.propwash.ui.client.theme.ThemeDraw;
import de.lardtom.propwash.ui.client.theme.ThemeText;
import de.lardtom.propwash.ui.client.widget.FlatButton;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** The "Brightness" tab in Propwash's configurator. Changes apply at once, so they can be judged in flight. */
public final class BrightnessTab extends ConfigTab {
    public static final String ID = Brightness.MOD_ID + ":brightness";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Component title() {
        return Component.translatable("propwash-brightness.tab.title");
    }

    private static Component hint() {
        return Component.translatable("propwash-brightness.tab.hint", BrightnessClient.KEY.getTranslatedKeyMessage());
    }

    private int hintHeight() {
        return ThemeText.wrappedHeight(host.font(), hint(), width);
    }

    @Override
    protected void build() {
        int top = y + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP + hintHeight() + Metrics.GAP;
        int w = Math.min(width, Metrics.COLUMN_MAX);
        host.addWidget(new FlatButton(x, top, w, Metrics.CONTROL_HEIGHT, enabledText(), FlatButton.Style.NORMAL, () -> {
            BrightnessConfig.enabled = !BrightnessConfig.enabled;
            BrightnessConfig.save();
            host.rebuild();
        }));
        top += Metrics.ROW_HEIGHT;
        host.addWidget(new StepSlider(x, top, w, Metrics.CONTROL_HEIGHT, BrightnessConfig.MIN_STRENGTH, 100, 5, BrightnessConfig.strength,
                v -> Component.translatable("propwash-brightness.tab.strength", (int) Math.round(v)), v -> {
            BrightnessConfig.strength = (int) Math.round(v);
            BrightnessConfig.save();
        }));
        reportBottom(top + Metrics.ROW_HEIGHT + Metrics.LINE_HEIGHT);
    }

    private static Component enabledText() {
        return CommonComponents.optionStatus(Component.translatable("propwash-brightness.tab.enabled"), BrightnessConfig.enabled);
    }

    @Override
    public void extract(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        ThemeDraw.sectionTitle(g, host.font(), title(), x, y, width);
        int top = y + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP;
        ThemeText.wrapped(g, host.font(), hint(), x, top, width, Palette.TEXT_MUTED);
        if (!BrightnessClient.allowed()) {
            top += hintHeight() + Metrics.GAP + 2 * Metrics.ROW_HEIGHT;
            ThemeText.text(g, host.font(), Component.translatable("propwash-brightness.blocked"), x, top, Palette.WARNING);
        }
    }

    @Override
    public void resetDefaults() {
        BrightnessConfig.enabled = false;
        BrightnessConfig.strength = BrightnessConfig.DEFAULT_STRENGTH;
        BrightnessConfig.save();
        host.rebuild();
    }
}
