package dev.roocky.emitreetabs.ui;

import dev.emi.emi.input.EmiInput;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import dev.roocky.emitreetabs.TreeTabsConfig;
import dev.roocky.emitreetabs.tab.TabGroup;
import dev.roocky.emitreetabs.tab.TreeTab;
import dev.roocky.emitreetabs.tab.TreeTabs;
import dev.roocky.emitreetabs.ui.TabLayout.Density;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.bom.ProgressState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * The tab strip drawn over EMI's recipe tree screen, and all of the input that belongs to it.
 *
 * <p>Where things <em>are</em> is {@link TabLayout}'s job; this class draws them and reacts to
 * clicks. Both sides read the same geometry, which is what stops a button from being drawn
 * somewhere other than where it can be clicked.
 *
 * <p>State is static because exactly one tree screen can be open at a time. {@link #reset()} clears
 * everything transient whenever a screen is (re)built.
 */
public final class TabBar {
	public static final int HEIGHT = TabLayout.HEIGHT;

	private static final int ICON_SIZE = TabLayout.ICON_SIZE;
	private static final int DRAG_SLOP = 4;

	private static double scroll;
	private static int dragIndex = -1;
	private static double dragOriginX;
	private static double dragX;
	private static boolean dragging;

	private static EditBox renameBox;
	private static int renameIndex = -1;

	private TabBar() {
	}

	// ---------------------------------------------------------------- layout

	public static boolean visible() {
		return TreeTabsConfig.enabled && TreeTabs.count() > 0;
	}

	/** Geometry for right now. Cheap to build, and deliberately never cached or held. */
	private static TabLayout layout(Screen screen) {
		return new TabLayout(screen.width, screen.height, TreeTabs.count(), TreeTabsConfig.barAtBottom);
	}

	public static int barY(Screen screen) {
		return layout(screen).barY;
	}

	/** True when the pointer is anywhere over the strip, including its background. */
	public static boolean isOver(Screen screen, double mouseX, double mouseY) {
		return visible() && layout(screen).isOver(mouseX, mouseY);
	}

	/** Scrolls just far enough that the given tab is fully on screen. */
	public static void ensureVisible(Screen screen, int index) {
		if (index < 0) {
			return;
		}
		scroll = layout(screen).ensureVisible(index, scroll);
	}

	// --------------------------------------------------------------- drawing

	public static void render(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		if (!visible()) {
			return;
		}
		TreeTabs.syncActiveCraftingMode();

		TabLayout l = layout(screen);
		scroll = l.clampScroll(scroll);

		Font font = Minecraft.getInstance().font;
		int y = l.barY;
		int hovered = l.tabAt(mouseX, mouseY, scroll);

		// Only the tabs actually on screen need their progress costed.
		TreeTabs.pollProgress(l.firstVisible(scroll), l.lastVisible(scroll));

		// Vanilla's own screen-background gradient behind the tabs: the tree would otherwise show
		// through the gaps between them, and EMI's tab art assumes a dimmed screen behind it.
		Gfx.gradient(graphics, 0, y, screen.width, y + HEIGHT, 0xC0101010, 0xD0101010);

		// EMI's order: unselected tabs, then the panel edge they hang off, then the selected tab,
		// whose open edge is drawn over the panel's border so the two read as one surface.
		int active = TreeTabs.activeIndex();
		graphics.enableScissor(l.stripLeft, y, l.stripLeft + l.stripWidth, y + HEIGHT);
		for (int i = 0; i < l.count; i++) {
			if (i == active || dragging && i == dragIndex) {
				continue;
			}
			int x = l.tabX(i, scroll);
			if (x + l.tabWidth < l.stripLeft || x > l.stripLeft + l.stripWidth) {
				continue;
			}
			drawTab(l, graphics, font, i, x, i == hovered, mouseX, mouseY);
		}
		graphics.disableScissor();
		drawShelf(l, graphics);
		if (active >= 0 && !(dragging && active == dragIndex)) {
			int x = l.tabX(active, scroll);
			if (x + l.tabWidth >= l.stripLeft && x <= l.stripLeft + l.stripWidth) {
				graphics.enableScissor(l.stripLeft, y, l.stripLeft + l.stripWidth, y + HEIGHT);
				drawTab(l, graphics, font, active, x, active == hovered, mouseX, mouseY);
				graphics.disableScissor();
			}
		}

		if (dragging && dragIndex >= 0) {
			drawTab(l, graphics, font, dragIndex, (int) (dragX - l.tabWidth / 2.0), true, -1, -1);
		}

		drawArrows(l, graphics, mouseX, mouseY);
		drawAllButton(l, graphics, mouseX, mouseY);
		drawAddButton(l, graphics, mouseX, mouseY);

		if (renameBox != null) {
			renameBox.extractRenderState(graphics, mouseX, mouseY, delta);
		} else if (hovered >= 0) {
			drawTooltip(screen, l, graphics, font, hovered, mouseX, mouseY);
		} else if (l.overAllButton(mouseX, mouseY)) {
			int crafting = TreeTabs.craftingCount();
			TabTooltip.render(graphics, font, List.of(
					Component.translatable("emi.tree_tabs.all.title"),
					Component.translatable("emi.tree_tabs.all.state", crafting, TreeTabs.count())
							.withStyle(ChatFormatting.GRAY),
					Component.translatable("emi.tree_tabs.all.hint").withStyle(ChatFormatting.DARK_GRAY)),
					screen.width, screen.height,
					new TabTooltip.Rect(0, l.barY, screen.width, TabLayout.HEIGHT),
					l.allButtonX() + TabLayout.ALL_BUTTON_WIDTH / 2, mouseX, mouseY);
		} else if (l.overAddButton(mouseX, mouseY) && TreeTabs.activeTab() != null) {
			TabTooltip.render(graphics, font, List.of(
					Component.translatable("emi.tree_tabs.fork"),
					Component.translatable("emi.tree_tabs.fork.desc").withStyle(ChatFormatting.GRAY)),
					screen.width, screen.height,
					new TabTooltip.Rect(0, l.barY, screen.width, TabLayout.HEIGHT),
					l.addButtonX() + TabLayout.ADD_BUTTON_WIDTH / 2, mouseX, mouseY);
		}
	}

	/**
	 * The edge of an EMI panel, along the side of the strip that faces the tree.
	 *
	 * <p>Drawn as a whole panel and cut down to its edge, so the shelf is whatever a resource pack
	 * makes EMI's panel border, corners pushed off screen.
	 */
	private static void drawShelf(TabLayout l, GuiGraphicsExtractor graphics) {
		int width = l.screenWidth;
		int shelfY = shelfY(l);
		graphics.enableScissor(0, shelfY, width, shelfY + TabLayout.SHELF);
		int panelY = l.barAtBottom ? shelfY - TabLayout.SHELF : shelfY;
		EmiSkin.panel(graphics, -TabLayout.SHELF, panelY, width + TabLayout.SHELF * 2, TabLayout.SHELF * 2);
		graphics.disableScissor();
	}

	private static int shelfY(TabLayout l) {
		return l.barAtBottom ? l.barY : l.barY + HEIGHT - TabLayout.SHELF;
	}

	/**
	 * How far a tab's art runs under the shelf. EMI overlaps its tabs into the panel by the same
	 * amount; that is where the selected piece's open edge covers the panel border.
	 */
	private static final int TAB_OVERLAP = 3;
	/** How much shorter an unselected tab is than the selected one, as on EMI's recipe screen. */
	private static final int TAB_DROP = 2;

	private static void drawTab(TabLayout l, GuiGraphicsExtractor graphics, Font font, int index,
			int x, boolean hovered, int mouseX, int mouseY) {
		TreeTab tab = TreeTabs.tab(index);
		if (tab == null) {
			return;
		}
		int width = l.tabWidth;
		boolean isActive = index == TreeTabs.activeIndex();
		int drop = isActive ? 0 : TAB_DROP;
		int artHeight = HEIGHT - TabLayout.SHELF - drop + TAB_OVERLAP;
		int artY = l.barAtBottom ? l.barY + TabLayout.SHELF - TAB_OVERLAP : l.barY + drop;
		// One pixel short of the slot, so neighbouring tabs keep EMI's gap between them.
		EmiSkin.tab(graphics, x, artY, width - 1, artHeight, isActive, l.barAtBottom);

		int contentY = l.contentY();
		if (hovered && !isActive) {
			EmiSkin.highlight(graphics, x + 2, contentY, width - 5, 16);
		}

		// The group's colour down the tab's leading edge. The strip does not reorder tabs into
		// their groups the way the sidebar does, so this is the only thing that can say a tab
		// belongs to a phase; it claims membership, not adjacency, which is all that is true.
		TabGroup group = tab.groupId >= 0 ? TreeTabs.group(tab.groupId) : null;
		if (group != null) {
			Gfx.fill(graphics, x + 2, contentY, x + 4, contentY + 16, group.colour);
		}

		// Progress as a line next to the shelf. Which tab is active no longer needs a colour of its
		// own: EMI's selected piece says that, the way it does on the recipe screen.
		int progress = progressColour(tab);
		if (progress != 0) {
			int lineY = l.barAtBottom ? contentY - 2 : contentY + 16;
			Gfx.fill(graphics, x + 2, lineY, x + width - 3, lineY + 2, progress);
		}

		// At icon density the tab is barely wider than the icon, so centre it rather than letting
		// it sit against the left edge with dead space to its right.
		int iconX = l.density == Density.ICON ? x + (width - 1 - ICON_SIZE) / 2 : x + 5;
		EmiIngredient icon = tab.icon();
		if (!icon.isEmpty()) {
			icon.render(graphics, iconX, contentY, 0f, EmiIngredient.RENDER_ICON);
			if (tab.craftingMode) {
				// A pip on the icon's corner: this tree is being built, not just read.
				Gfx.fill(graphics, iconX + ICON_SIZE - 4, contentY + ICON_SIZE - 4,
						iconX + ICON_SIZE + 1, contentY + ICON_SIZE + 1, 0xFF000000);
				Gfx.fill(graphics, iconX + ICON_SIZE - 3, contentY + ICON_SIZE - 3,
						iconX + ICON_SIZE, contentY + ICON_SIZE, TabPalette.CRAFTING);
			}
		}

		// A parked tree has stopped asking for materials. The sidebar dims it; so should this, or
		// the same tab reads as two different states depending on which layout is up.
		if (TreeTabs.isParked(tab)) {
			Gfx.fill(graphics, x + 2, contentY - 1, x + width - 3, contentY + 17, TabPalette.PARKED);
		}

		boolean closeShown = l.closeVisible(hovered, isActive);
		int budget = l.labelBudget(closeShown);
		if (budget > 4) {
			Gfx.text(graphics, font, tab.trimmedLabel(font, budget), x + 5 + ICON_SIZE + 3, contentY + 4,
					isActive ? EmiSkin.TEXT : EmiSkin.TEXT_DIM, true);
		}

		if (closeShown) {
			TabLayout.Rect r = l.closeRect(index, scroll, hovered, isActive);
			// The drag ghost is drawn away from its real position, so shift the target with it.
			int rx = r.x() + (x - l.tabX(index, scroll));
			boolean closeHovered = mouseX >= rx && mouseX < rx + r.width()
					&& mouseY >= r.y() && mouseY < r.y() + r.height();
			if (l.density == Density.ICON) {
				// A badge, not an inline button: the rest of the tab has to stay selectable.
				EmiSkin.button(graphics, rx, r.y(), r.width(), r.height(),
						EmiSkin.State.of(true, closeHovered));
			}
			Icons.centred(graphics, Icons.CLOSE, rx, r.y(), r.width(), r.height(),
					closeHovered ? TabPalette.CLOSE_HOVER : EmiSkin.TEXT_DIM);
		}
	}

	/** Scroll affordances, so a long strip does not look like it simply ends. EMI's own arrows. */
	private static void drawArrows(TabLayout l, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (!l.scrolling) {
			return;
		}
		int y = l.contentY() + (ICON_SIZE - EmiSkin.ARROW_SIZE) / 2;
		boolean canLeft = scroll > 0.5;
		boolean canRight = scroll < l.maxScroll - 0.5;
		EmiSkin.arrow(graphics, l.leftArrowX(), y, true,
				EmiSkin.State.of(canLeft, l.overLeftArrow(mouseX, mouseY)));
		EmiSkin.arrow(graphics, l.rightArrowX(), y, false,
				EmiSkin.State.of(canRight, l.overRightArrow(mouseX, mouseY)));
	}

	/**
	 * Switches every tab between viewing and crafting.
	 *
	 * <p>Shows how many are being crafted, because with a dozen tabs the state is otherwise only
	 * legible by scanning every icon for its corner pip.
	 */
	private static void drawAllButton(TabLayout l, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (l.count == 0) {
			return;
		}
		int x = l.allButtonX();
		int y = l.contentY() - 1;
		int w = TabLayout.ALL_BUTTON_WIDTH;
		int crafting = TreeTabs.craftingCount();
		EmiSkin.button(graphics, x, y, w, ICON_SIZE + 2, EmiSkin.State.of(true, l.overAllButton(mouseX, mouseY)));
		Icons.centred(graphics, Icons.CRAFT_ALL, x, y, w, ICON_SIZE + 2,
				crafting == 0 ? EmiSkin.TEXT_DIM : TabPalette.CRAFTING);
		if (crafting > 0) {
			Gfx.fill(graphics, x + w - 5, y + 2, x + w - 2, y + 5, TabPalette.CRAFTING);
		}
	}

	private static void drawAddButton(TabLayout l, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (TreeTabs.activeTab() == null) {
			return;
		}
		int x = l.addButtonX();
		int y = l.contentY() - 1;
		boolean hovered = l.overAddButton(mouseX, mouseY);
		EmiSkin.button(graphics, x, y, TabLayout.ADD_BUTTON_WIDTH, ICON_SIZE + 2, EmiSkin.State.of(true, hovered));
		Icons.centred(graphics, Icons.NEW_TAB, x, y, TabLayout.ADD_BUTTON_WIDTH, ICON_SIZE + 2,
				hovered ? EmiSkin.TEXT : EmiSkin.TEXT_DIM);
	}

	private static void drawTooltip(Screen screen, TabLayout l, GuiGraphicsExtractor graphics, Font font,
			int index, int mouseX, int mouseY) {
		TreeTab tab = TreeTabs.tab(index);
		if (tab == null) {
			return;
		}
		List<Component> lines = new ArrayList<>();
		lines.add(tab.displayName());
		if (tab.customName != null) {
			lines.add(tab.goalName().copy().withStyle(ChatFormatting.GRAY));
		}
		lines.add(Component.translatable("emi.tree_tabs.batches", tab.batches()).withStyle(ChatFormatting.GRAY));
		TabGroup group = tab.groupId >= 0 ? TreeTabs.group(tab.groupId) : null;
		if (group != null) {
			// The stripe says "in a group"; only the name says which one, and the strip has no
			// room to draw it.
			lines.add(Component.translatable("emi.tree_tabs.group.member", group.name)
					.withStyle(ChatFormatting.GRAY));
			if (group.parked) {
				lines.add(Component.translatable("emi.tree_tabs.group.parked")
						.withStyle(ChatFormatting.GOLD));
			}
		}
		if (TreeTabsConfig.showProgress) {
			lines.add(progressText(tab.progress));
		}
		lines.add(tab.craftingMode
				? Component.translatable("emi.tree_tabs.mode.craft").withStyle(ChatFormatting.AQUA)
				: Component.translatable("emi.tree_tabs.mode.view").withStyle(ChatFormatting.DARK_GRAY));
		lines.add(Component.translatable("emi.tree_tabs.hint.select").withStyle(ChatFormatting.DARK_GRAY));
		lines.add(Component.translatable("emi.tree_tabs.hint.rename").withStyle(ChatFormatting.DARK_GRAY));
		lines.add(Component.translatable("emi.tree_tabs.hint.close").withStyle(ChatFormatting.DARK_GRAY));
		lines.add(Component.translatable("emi.tree_tabs.hint.crafting").withStyle(ChatFormatting.DARK_GRAY));
		// Anchored to the tab and pushed clear of the whole strip: at the top of the screen the
		// default positioner puts this straight over the bar it describes.
		TabTooltip.render(graphics, font, lines, screen.width, screen.height,
				new TabTooltip.Rect(0, l.barY, screen.width, TabLayout.HEIGHT),
				l.tabX(index, scroll) + l.tabWidth / 2, mouseX, mouseY);
	}

	/** The progress line's colour, or 0 for no line at all. */
	private static int progressColour(TreeTab tab) {
		if (!TreeTabsConfig.showProgress || tab.progress == null) {
			return 0;
		}
		// Deliberately not a switch: switching on another mod's enum makes javac emit a synthetic
		// TabBar$1 switch-map class, one more thing that has to resolve at runtime.
		if (tab.progress == ProgressState.COMPLETED) {
			return TabPalette.PROGRESS_COMPLETE;
		}
		if (tab.progress == ProgressState.PARTIAL) {
			return TabPalette.PROGRESS_PARTIAL;
		}
		return TabPalette.PROGRESS_NONE;
	}

	private static Component progressText(ProgressState state) {
		if (state == null) {
			state = ProgressState.UNSTARTED;
		}
		if (state == ProgressState.COMPLETED) {
			return Component.translatable("emi.tree_tabs.progress.complete").withStyle(ChatFormatting.GREEN);
		}
		if (state == ProgressState.PARTIAL) {
			return Component.translatable("emi.tree_tabs.progress.partial").withStyle(ChatFormatting.GOLD);
		}
		return Component.translatable("emi.tree_tabs.progress.unstarted").withStyle(ChatFormatting.GRAY);
	}

	// ----------------------------------------------------------------- input

	public static boolean mouseClicked(Screen screen, double mouseX, double mouseY, int button) {
		if (!visible()) {
			return false;
		}
		if (renameBox != null) {
			if (renameBox.mouseClicked(Gfx.click(mouseX, mouseY, button), false)) {
				return true;
			}
			commitRename();
		}
		TabLayout l = layout(screen);
		if (!l.isOver(mouseX, mouseY)) {
			return false;
		}

		if (button == 0 && l.overLeftArrow(mouseX, mouseY)) {
			scroll = l.clampScroll(scroll - l.tabWidth);
			return true;
		}
		if (button == 0 && l.overRightArrow(mouseX, mouseY)) {
			scroll = l.clampScroll(scroll + l.tabWidth);
			return true;
		}
		if (button == 0 && l.overAllButton(mouseX, mouseY)) {
			click();
			TreeTabs.toggleAllCrafting();
			return true;
		}
		if (button == 0 && l.overAddButton(mouseX, mouseY) && TreeTabs.activeTab() != null) {
			click();
			TreeTabs.duplicate(TreeTabs.activeIndex());
			ensureVisible(screen, TreeTabs.activeIndex());
			return true;
		}

		int index = l.tabAt(mouseX, mouseY, scroll);
		if (index < 0) {
			// Swallow clicks on empty strip so they do not pan the tree underneath.
			return true;
		}

		boolean isActive = index == TreeTabs.activeIndex();
		if (button == 2 || (button == 0 && l.overClose(index, mouseX, mouseY, scroll, true, isActive))) {
			click();
			TreeTabs.close(index);
			ensureVisible(screen, TreeTabs.activeIndex());
			return true;
		}
		if (button == 1) {
			startRename(screen, index);
			return true;
		}
		if (button == 0 && EmiInput.isControlDown()) {
			click();
			TreeTabs.toggleCrafting(index);
			return true;
		}
		if (button == 0) {
			click();
			TreeTabs.select(index);
			ensureVisible(screen, index);
			dragIndex = index;
			dragOriginX = mouseX;
			dragX = mouseX;
			dragging = false;
			return true;
		}
		return true;
	}

	public static boolean mouseDragged(Screen screen, double mouseX, double mouseY, int button) {
		if (!visible() || dragIndex < 0 || button != 0) {
			return false;
		}
		dragX = mouseX;
		if (!dragging && Math.abs(mouseX - dragOriginX) > DRAG_SLOP) {
			dragging = true;
		}
		return true;
	}

	/**
	 * BoMScreen does not override mouseReleased, so there is nothing to inject into. Polling the
	 * button once a frame is enough to finish a drag.
	 */
	public static void tickDrag(Screen screen) {
		if (dragIndex < 0) {
			return;
		}
		long window = Minecraft.getInstance().getWindow().handle();
		if (GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_RELEASE) {
			return;
		}
		if (dragging) {
			int target = layout(screen).dropTarget(dragX, scroll);
			if (target != dragIndex) {
				TreeTabs.move(dragIndex, target);
				ensureVisible(screen, TreeTabs.activeIndex());
			}
		}
		dragIndex = -1;
		dragging = false;
	}

	public static boolean mouseScrolled(Screen screen, double mouseX, double mouseY, double amount) {
		if (!visible()) {
			return false;
		}
		TabLayout l = layout(screen);
		if (!l.isOver(mouseX, mouseY)) {
			return false;
		}
		if (renameBox != null || l.maxScroll <= 0) {
			// Nothing to scroll, but still swallow it so the tree does not zoom under the bar.
			return true;
		}
		scroll = l.clampScroll(scroll - amount * l.tabWidth / 2.0);
		return true;
	}

	public static boolean keyPressed(Screen screen, int keyCode, int scanCode, int modifiers) {
		if (!TreeTabsConfig.enabled) {
			return false;
		}
		if (renameBox != null) {
			if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
				cancelRename();
				return true;
			}
			if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
				commitRename();
				return true;
			}
			renameBox.keyPressed(Gfx.key(keyCode, scanCode, modifiers));
			return true;
		}
		if (!TreeTabsConfig.keyboardShortcuts) {
			return false;
		}
		if (keyCode == GLFW.GLFW_KEY_F2 && TreeTabs.activeTab() != null) {
			// In the sidebar the rename happens there, in place on the row. This class's own box
			// is painted by render(), which the sidebar layout never calls.
			if (TabUi.vertical(screen)) {
				return TreeSidebar.renameHovered(screen, mouseX(), mouseY());
			}
			startRename(screen, TreeTabs.activeIndex());
			return true;
		}
		if (!EmiInput.isControlDown()) {
			return false;
		}
		switch (keyCode) {
			case GLFW.GLFW_KEY_R -> {
				// Ctrl+Shift+R, not Ctrl+R: EMI's tree screen hard-codes Ctrl+R to show a random
				// tree. Taking it meant EMI's shortcut worked only while no tab was open, and
				// silently did something else the moment one was. Plain Ctrl+R stays EMI's.
				if (!EmiInput.isShiftDown()) {
					return false;
				}
				// The toolbar button is the discoverable way in; this is the one that still works
				// on the strip, which has no toolbar, and on a panel too narrow for the button.
				click();
				TreeSidebar.openChoices(screen);
				return true;
			}
			case GLFW.GLFW_KEY_G -> {
				// Ctrl+G makes a phase out of the active tree. A keybind as well as the sidebar
				// button, because the strip has no toolbar to put a button in.
				if (TreeTabs.activeTab() != null) {
					click();
					TreeSidebar.newGroup(screen);
				}
				return true;
			}
			case GLFW.GLFW_KEY_TAB -> {
				TreeTabs.selectRelative(EmiInput.isShiftDown() ? -1 : 1);
				ensureVisible(screen, TreeTabs.activeIndex());
				return true;
			}
			case GLFW.GLFW_KEY_W -> {
				if (TreeTabs.activeTab() != null) {
					click();
					TreeTabs.close(TreeTabs.activeIndex());
					ensureVisible(screen, TreeTabs.activeIndex());
				}
				return true;
			}
			case GLFW.GLFW_KEY_T -> {
				if (EmiInput.isShiftDown() && TreeTabs.hasClosedTabs()) {
					click();
					TreeTabs.reopenClosed();
					ensureVisible(screen, TreeTabs.activeIndex());
					return true;
				}
				return false;
			}
			case GLFW.GLFW_KEY_A -> {
				if (TreeTabs.count() > 0) {
					click();
					TreeTabs.toggleAllCrafting();
					return true;
				}
				return false;
			}
			case GLFW.GLFW_KEY_D -> {
				if (TreeTabs.activeTab() != null) {
					click();
					TreeTabs.duplicate(TreeTabs.activeIndex());
					ensureVisible(screen, TreeTabs.activeIndex());
				}
				return true;
			}
			default -> {
				if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_9) {
					int slot = keyCode - GLFW.GLFW_KEY_1;
					int index = slot == 8 ? TreeTabs.count() - 1 : slot;
					if (index >= 0 && index < TreeTabs.count()) {
						TreeTabs.select(index);
						ensureVisible(screen, index);
					}
					return true;
				}
				return false;
			}
		}
	}

	public static boolean isRenaming() {
		return renameBox != null;
	}

	// ---------------------------------------------------------------- rename

	/** Where the pointer is, in GUI pixels, for the gestures that care which row it is over. */
	private static double mouseX() {
		Minecraft client = Minecraft.getInstance();
		return client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth()
				/ client.getWindow().getScreenWidth();
	}

	private static double mouseY() {
		Minecraft client = Minecraft.getInstance();
		return client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight()
				/ client.getWindow().getScreenHeight();
	}

	private static void startRename(Screen screen, int index) {
		TreeTab tab = TreeTabs.tab(index);
		if (tab == null) {
			return;
		}
		TreeTabs.select(index);
		ensureVisible(screen, index);

		TabLayout l = layout(screen);
		int x = l.tabX(index, scroll);
		// At icon density a tab is far too narrow to type in, so the box borrows room from its
		// neighbours rather than being unusably small.
		int boxWidth = Math.max(80, l.tabWidth - 4);
		x = Math.min(x + 2, l.stripLeft + l.stripWidth - boxWidth);
		x = Math.max(x, l.stripLeft);
		renameBox = new EditBox(Minecraft.getInstance().font, x, l.contentY(), boxWidth, 16,
				Component.translatable("emi.tree_tabs.rename"));
		renameBox.setMaxLength(48);
		renameBox.setBordered(true);
		renameBox.setValue(tab.customName != null ? tab.customName : tab.goalName().getString());
		renameBox.moveCursorToEnd(false);
		renameBox.setHighlightPos(0);
		renameIndex = index;
		screen.setFocused(renameBox);
		renameBox.setFocused(true);
	}

	private static void commitRename() {
		if (renameBox == null) {
			return;
		}
		TreeTabs.rename(renameIndex, renameBox.getValue());
		clearRename();
	}

	private static void cancelRename() {
		clearRename();
	}

	private static void clearRename() {
		Screen screen = Minecraft.getInstance().gui.screen();
		if (screen != null && screen.getFocused() == renameBox) {
			screen.setFocused(null);
		}
		renameBox = null;
		renameIndex = -1;
	}

	private static void click() {
		Minecraft.getInstance().getSoundManager().play(
				SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
	}

	/** Called whenever the tree screen is (re)initialised. */
	public static void reset() {
		clearRename();
		dragIndex = -1;
		dragging = false;
	}
}
