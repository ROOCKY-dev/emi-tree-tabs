package dev.roocky.emitreetabs.ui;

import org.joml.Matrix3x2fStack;

import dev.emi.emi.api.stack.EmiIngredient;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;

/**
 * One line of a material's breakdown, drawn as the thing itself rather than its name.
 *
 * <p>"20 for Blast Furnace" is a sentence you read; an icon and two numbers is something you take
 * in. Item names are also long and unpredictable — a modpack's are routinely forty characters —
 * which made the widest line decide the tooltip's width and pushed it off the screen edge.
 *
 * <p>The line says both numbers, which is what a name-only line could not: <em>how many of the
 * thing</em> and <em>how much of the material that takes</em>. Without the first, "2 for Redstone
 * Torch" does not tell you whether that is two redstone for one torch or for two.
 */
public final class AttributionLine implements ClientTooltipComponent {

	/** Item icons are 16px; drawn at this scale a line stays close to a text line's height. */
	private static final float SCALE = 0.75f;
	private static final int ICON = (int) (16 * SCALE);
	private static final int GAP = 4;

	private final EmiIngredient icon;
	private final Component count;
	private final Component amount;
	private final int indent;

	/**
	 * @param icon   what the material is going into — a tree's goal, or a sub-craft
	 * @param count  how many of it are needed, in full
	 * @param amount how much of the hovered material that takes
	 * @param indent nesting depth, so a sub-craft sits under the tree it belongs to
	 */
	public AttributionLine(EmiIngredient icon, long count, long amount, int indent) {
		this.icon = icon;
		this.count = Component.translatable("emi.tree_tabs.attribution.count", count);
		this.amount = Component.translatable("emi.tree_tabs.attribution.amount", amount);
		this.indent = indent;
	}

	/** 26.x passes the font to every size query; this line's height does not depend on it. */
	@Override
	public int getHeight(Font font) {
		return ICON + 2;
	}

	@Override
	public int getWidth(Font font) {
		return indentPixels() + ICON + GAP + font.width(count) + GAP * 2 + font.width(amount);
	}

	private int indentPixels() {
		return 4 + indent * 8;
	}

	@Override
	public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
		int ix = x + indentPixels();
		Matrix3x2fStack pose = graphics.pose();
		pose.pushMatrix();
		// Scaled about the icon's own corner, so the text beside it keeps its baseline.
		pose.translate(ix, y);
		pose.scale(SCALE, SCALE);
		icon.render(graphics, 0, 0, 0f, EmiIngredient.RENDER_ICON);
		pose.popMatrix();
	}

	/**
	 * Up to 1.21.1 tooltip text went straight into a vertex buffer with a matrix; 26.x hands the
	 * component the same drawing surface as everything else and queues the text itself.
	 */
	@Override
	public void extractText(GuiGraphicsExtractor graphics, Font font, int x, int y) {
		int tx = x + indentPixels() + ICON + GAP;
		// Centred against the icon rather than sat on the tooltip's text baseline, which would
		// leave every line looking like it had slipped.
		int ty = y + (ICON - 8) / 2;
		graphics.text(font, count, tx, ty, 0xFFFFFFFF, false);
		graphics.text(font, amount, tx + font.width(count) + GAP * 2, ty, 0xFF9AA0D6, false);
	}
}
