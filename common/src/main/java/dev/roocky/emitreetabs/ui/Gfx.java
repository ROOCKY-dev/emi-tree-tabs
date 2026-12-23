package dev.roocky.emitreetabs.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The handful of drawing and input calls whose shape changed in Minecraft 26.x, in one place.
 *
 * <p>26.x replaced {@code GuiGraphics} with {@code GuiGraphicsExtractor}, renamed the text calls,
 * made every fill and blit name its render pipeline, and moved input to event records. Routing the
 * mod's calls through here keeps those details out of every screen class, so the next rename is a
 * one-file change rather than a fifteen-file one.
 *
 * <p>Colours: since 1.21.6 a text or fill colour without an alpha byte is drawn fully transparent,
 * which is an invisible bug rather than a visible one. A colour written as bare {@code 0xRRGGBB}
 * is treated as opaque here, which is what it always meant in this mod.
 */
public final class Gfx {

	private Gfx() {
	}

	/** A colour with no alpha byte, read as opaque. Any explicit alpha is kept as written. */
	public static int argb(int colour) {
		return (colour >>> 24) == 0 ? colour | 0xFF000000 : colour;
	}

	/** Fills the rectangle from (x1, y1) to (x2, y2), right and bottom edges exclusive. */
	public static void fill(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int colour) {
		g.fill(RenderPipelines.GUI, x1, y1, x2, y2, argb(colour));
	}

	/** A vertical gradient, top colour to bottom colour. */
	public static void gradient(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom) {
		g.fillGradient(x1, y1, x2, y2, argb(top), argb(bottom));
	}

	// The old drawString defaulted to a shadow when none was asked for; these keep that default.

	public static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int colour) {
		text(g, font, text, x, y, colour, true);
	}

	public static void text(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int colour) {
		text(g, font, text, x, y, colour, true);
	}

	public static void text(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, int x, int y,
			int colour) {
		text(g, font, text, x, y, colour, true);
	}

	public static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int colour,
			boolean shadow) {
		g.text(font, Component.literal(text), x, y, argb(colour), shadow);
	}

	public static void text(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int colour,
			boolean shadow) {
		g.text(font, text, x, y, argb(colour), shadow);
	}

	public static void text(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, int x, int y,
			int colour, boolean shadow) {
		g.text(font, text, x, y, argb(colour), shadow);
	}

	/** Text with a shadow, centred on {@code centreX}. */
	public static void centred(GuiGraphicsExtractor g, Font font, Component text, int centreX, int y,
			int colour) {
		g.centeredText(font, text.getVisualOrderText(), centreX, y, argb(colour));
	}

	/** A click, rebuilt as the event record an {@code EditBox} now takes. */
	public static MouseButtonEvent click(double mouseX, double mouseY, int button) {
		return new MouseButtonEvent(mouseX, mouseY, new MouseButtonInfo(button, 0));
	}

	/** A key press, rebuilt as the event record an {@code EditBox} now takes. */
	public static KeyEvent key(int keyCode, int scanCode, int modifiers) {
		return new KeyEvent(keyCode, scanCode, modifiers);
	}

	/**
	 * Whether the left mouse button is down right now, for finishing drags whose release the tree
	 * screen never reports.
	 *
	 * <p>Up to 1.21.1 this asked GLFW directly. The 26.x build does not put LWJGL on the shared
	 * module's compile path, and the game's own mouse handler already tracks the button, so asking
	 * it is both simpler and one dependency fewer.
	 */
	public static boolean leftButtonHeld() {
		return Minecraft.getInstance().mouseHandler.isLeftPressed();
	}
}
