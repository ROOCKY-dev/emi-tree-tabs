package dev.roocky.emitreetabs.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Routes the tree screen's events to whichever tab layout is in use.
 *
 * <p>There are two: the horizontal strip ({@link TabBar}) and the attached sidebar
 * ({@link TreeSidebar}). Exactly one is live at a time, decided by config and by whether the screen
 * can actually host a sidebar.
 *
 * <p>This exists so the mixin has one thing to call. Injecting into another mod's private screen is
 * the most fragile part of this mod, and the version of it that asked "which layout is it?" at
 * every one of seven injection points would be the version that quietly diverges.
 */
public final class TabUi {

	private TabUi() {
	}

	/** True when the sidebar, rather than the strip, is drawing the tabs. */
	public static boolean vertical(Screen screen) {
		return TreeSidebar.active(screen);
	}

	/**
	 * Draws the tab UI over the tree.
	 *
	 * <p>Up to 1.21.1 this pushed the strip to z 210 so item icons (z 150 to 158) and their counts
	 * (z 200) underneath could not show through it. 26.x drawing has no depth axis any more: what is
	 * drawn later in a stratum covers what came before, and {@code nextStratum()} starts a new layer
	 * that sits above everything already queued, item models included. Starting one here does the job
	 * the z translate did. It also means EMI's own tooltip, which EMI defers to a stratum of its own
	 * after the screen has drawn, still lands on top of the strip.
	 */
	public static void render(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		graphics.nextStratum();
		renderTabs(screen, graphics, mouseX, mouseY, delta);
		// Drawn last so they sit over both layouts.
		RowName.render(graphics, mouseX, mouseY, delta);
		BatchInput.render(screen, graphics, mouseX, mouseY, delta);
	}

	private static void renderTabs(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		if (vertical(screen)) {
			TreeSidebar.tickDrag(screen);
			TreeSidebar.render(screen, graphics, mouseX, mouseY, delta);
		} else {
			TabBar.tickDrag(screen);
			TabBar.render(screen, graphics, mouseX, mouseY, delta);
		}
	}

	/** Whether the pointer is over the tabs, and so the tree beneath should ignore it. */
	public static boolean isOver(Screen screen, double mouseX, double mouseY) {
		if (BatchInput.isOver(mouseX, mouseY)) {
			return true;
		}
		return vertical(screen)
				? TreeSidebar.isOver(screen, mouseX, mouseY)
				: TabBar.isOver(screen, mouseX, mouseY);
	}

	public static boolean mouseClicked(Screen screen, double mouseX, double mouseY, int button) {
		if (BatchInput.mouseClicked(screen, mouseX, mouseY, button)) {
			return true;
		}
		if (RowName.mouseClicked(screen, mouseX, mouseY, button)) {
			return true;
		}
		return vertical(screen)
				? TreeSidebar.mouseClicked(screen, mouseX, mouseY, button)
				: TabBar.mouseClicked(screen, mouseX, mouseY, button);
	}

	/**
	 * Dragging reorders tabs in both layouts, but they do not mean the same thing.
	 *
	 * <p>On the strip a drop is one number, because tabs are one flat list. In the sidebar it also
	 * decides which group the tab joins, since the rows are derived from group membership — see
	 * {@link SidebarDrag}.
	 */
	public static boolean mouseDragged(Screen screen, double mouseX, double mouseY, int button) {
		return vertical(screen)
				? TreeSidebar.mouseDragged(screen, mouseX, mouseY, button)
				: TabBar.mouseDragged(screen, mouseX, mouseY, button);
	}

	public static boolean mouseScrolled(Screen screen, double mouseX, double mouseY, double amount) {
		return vertical(screen)
				? TreeSidebar.mouseScrolled(screen, mouseX, mouseY, amount)
				: TabBar.mouseScrolled(screen, mouseX, mouseY, amount);
	}

	/**
	 * Keyboard shortcuts stay with {@link TabBar} whichever layout is showing.
	 *
	 * <p>They are about tabs, not about where tabs are drawn — Ctrl+Tab should cycle trees the same
	 * way in both — and the rename box lives there too.
	 */
	public static boolean keyPressed(Screen screen, int keyCode, int scanCode, int modifiers) {
		if (BatchInput.keyPressed(screen, keyCode, scanCode, modifiers)) {
			return true;
		}
		// Before the shortcuts below: while a name is being typed, every key belongs to the box.
		if (RowName.keyPressed(screen, keyCode, scanCode, modifiers)) {
			return true;
		}
		return TabBar.keyPressed(screen, keyCode, scanCode, modifiers);
	}


	public static void ensureVisible(Screen screen, int index) {
		if (vertical(screen)) {
			TreeSidebar.ensureVisible(screen, index);
		} else {
			TabBar.ensureVisible(screen, index);
		}
	}

	/** Called whenever the tree screen is rebuilt, or the world goes away. */
	public static void reset() {
		RowName.reset();
		BatchInput.close(null);
		TabBar.reset();
		TreeSidebar.reset();
	}
}
