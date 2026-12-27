package com.github.lunatrius.core.client.gui;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

public class GuiScreenBase extends GuiScreen {
    protected final GuiScreen parentScreen;

    protected List<GuiTextField> textFields = new ArrayList<>();

    public GuiScreenBase() {
        this(null);
    }

    public GuiScreenBase(final GuiScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        this.labelList.clear();
        this.textFields.clear();
    }

    @Override
    protected void mouseClicked(final int mouseX, final int mouseY, final int mouseButton) {
        for (final GuiButton button : this.buttonList) {
            if (button instanceof GuiNumericField) {
                final GuiNumericField numericField = (GuiNumericField) button;
                numericField.mouseClicked(mouseX, mouseY, mouseButton);
            }
        }

        for (final GuiTextField textField : this.textFields) {
            textField.mouseClicked(mouseX, mouseY, mouseButton);
        }

        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(final char character, final int code) {
        if (code == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(this.parentScreen);
            return;
        }

        for (final GuiButton button : this.buttonList) {
            if (button instanceof GuiNumericField) {
                final GuiNumericField numericField = (GuiNumericField) button;
                numericField.keyTyped(character, code);

                if (numericField.isFocused()) {
                    actionPerformed(numericField);
                }
            }
        }

        for (final GuiTextField textField : this.textFields) {
            textField.textboxKeyTyped(character, code);
        }

        super.keyTyped(character, code);
    }

    protected void drawWrappedHoveringText(final List<String> lines, final int mouseX, final int mouseY, final int maxWidth) {
        final List<String> wrapped = new ArrayList<>();
        for (final String line : lines) {
            if (line.isEmpty()) {
                wrapped.add(line);
            } else {
                wrapped.addAll(this.fontRendererObj.listFormattedStringToWidth(line, maxWidth));
            }
        }

        drawHoveringText(wrapped, mouseX, mouseY);
        // drawHoveringText leaves this enabled, which would darken what's drawn next
        GlStateManager.disableLighting();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();

        for (final GuiButton button : this.buttonList) {
            if (button instanceof GuiNumericField) {
                final GuiNumericField numericField = (GuiNumericField) button;
                numericField.updateCursorCounter();
            }
        }

        for (final GuiTextField textField : this.textFields) {
            textField.updateCursorCounter();
        }
    }

    @Override
    public void drawScreen(final int mouseX, final int mouseY, final float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);

        for (final GuiTextField textField : this.textFields) {
            textField.drawTextBox();
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
