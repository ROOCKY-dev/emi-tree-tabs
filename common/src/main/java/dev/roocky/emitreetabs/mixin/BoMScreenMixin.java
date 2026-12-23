package dev.roocky.emitreetabs.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.roocky.emitreetabs.tab.TreeTabs;
import dev.roocky.emitreetabs.ui.TabUi;
import dev.roocky.emitreetabs.ui.TreeScreenHooks;
import dev.emi.emi.screen.BoMScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Puts the tab strip on EMI's recipe tree screen.
 *
 * <p>On 26.x the game ships unobfuscated, so nothing here is remapped; the {@code remap = false}
 * markers are kept only because they are harmless and keep this file close to the 1.21.1 one.
 *
 * <p>26.x passes clicks and key presses as event records instead of loose numbers. The handlers
 * unpack them at the door, so {@link TabUi} and everything behind it keeps one plain-number input
 * path and does not care which game version called it.
 */
@Mixin(BoMScreen.class)
public abstract class BoMScreenMixin extends Screen implements TreeScreenHooks {

	@Shadow(remap = false)
	private double offX;

	@Shadow(remap = false)
	private double offY;

	@Shadow(remap = false)
	private static int zoom;

	@Shadow(remap = false)
	public abstract void recalculateTree();

	private BoMScreenMixin(Component title) {
		super(title);
	}

	// ------------------------------------------------------------ view state

	@Override
	public double emitreetabs$offX() {
		return offX;
	}

	@Override
	public void emitreetabs$offX(double value) {
		offX = value;
	}

	@Override
	public double emitreetabs$offY() {
		return offY;
	}

	@Override
	public void emitreetabs$offY(double value) {
		offY = value;
	}

	@Override
	public int emitreetabs$zoom() {
		return zoom;
	}

	@Override
	public void emitreetabs$zoom(int value) {
		zoom = value;
	}

	@Override
	public void emitreetabs$recalculate() {
		recalculateTree();
	}

	// -------------------------------------------------------------- lifecycle

	@Inject(method = "init()V", at = @At("HEAD"))
	private void emitreetabs$initHead(CallbackInfo ci) {
		TabUi.reset();
		// Catches the case where the deferred restore has not run yet.
		TreeTabs.tryRestore();
		// EMI may have set a tree without going through setGoal; make sure a tab owns it.
		TreeTabs.adoptCurrentTree();
	}

	@Inject(method = "init()V", at = @At("TAIL"))
	private void emitreetabs$initTail(CallbackInfo ci) {
		TreeTabs.applyViewport();
		TabUi.ensureVisible(this, TreeTabs.activeIndex());
	}

	@Inject(method = "onClose()V", at = @At("HEAD"))
	private void emitreetabs$onClose(CallbackInfo ci) {
		TreeTabs.captureViewport();
		TabUi.reset();
		TreeTabs.flush();
	}

	// ---------------------------------------------------------------- drawing

	/** 26.x split drawing into "extract what to draw" and a later render pass; this is the former. */
	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("TAIL"))
	private void emitreetabs$render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		TabUi.render(this, graphics, mouseX, mouseY, delta);
	}

	/**
	 * Stops the tree underneath the strip from reacting to a pointer that is over the strip. EMI
	 * routes tooltips, clicks and the favourite keybind through this one lookup, so blocking it here
	 * covers all three. Optional: if EMI ever renames it the bar still works, tooltips just bleed.
	 */
	@Inject(method = "getHoveredStack", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
	private void emitreetabs$suppressHoverUnderBar(int mouseX, int mouseY, CallbackInfoReturnable<Object> cir) {
		if (TabUi.isOver(this, mouseX, mouseY)) {
			cir.setReturnValue(null);
		}
	}

	// ------------------------------------------------------------------ input

	@Inject(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z", at = @At("HEAD"),
			cancellable = true)
	private void emitreetabs$mouseClicked(MouseButtonEvent event, boolean doubleClick,
			CallbackInfoReturnable<Boolean> cir) {
		if (TabUi.mouseClicked(this, event.x(), event.y(), event.button())) {
			cir.setReturnValue(true);
		}
	}

	/**
	 * EMI's own click handling folds branches, picks recipes and sets the ideal batch count without
	 * telling anyone. RETURN, not TAIL: the method returns from several places. A click this mod
	 * handled was cancelled at HEAD and never gets here.
	 */
	@Inject(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z", at = @At("RETURN"))
	private void emitreetabs$afterMouseClicked(MouseButtonEvent event, boolean doubleClick,
			CallbackInfoReturnable<Boolean> cir) {
		TreeTabs.onTreeScreenInput();
	}

	@Inject(method = "mouseDragged(Lnet/minecraft/client/input/MouseButtonEvent;DD)Z", at = @At("HEAD"),
			cancellable = true)
	private void emitreetabs$mouseDragged(MouseButtonEvent event, double deltaX, double deltaY,
			CallbackInfoReturnable<Boolean> cir) {
		if (TabUi.mouseDragged(this, event.x(), event.y(), event.button())) {
			cir.setReturnValue(true);
		}
	}

	/** 1.20.2 added a horizontal axis ahead of the vertical one; only the vertical is used. */
	@Inject(method = "mouseScrolled(DDDD)Z", at = @At("HEAD"), cancellable = true)
	private void emitreetabs$mouseScrolled(double mouseX, double mouseY, double scrollX, double amount,
			CallbackInfoReturnable<Boolean> cir) {
		if (TabUi.mouseScrolled(this, mouseX, mouseY, amount)) {
			cir.setReturnValue(true);
		}
	}

	/** EMI's batch scroll changes {@code BoM.tree.batches} in place. */
	@Inject(method = "mouseScrolled(DDDD)Z", at = @At("RETURN"))
	private void emitreetabs$afterMouseScrolled(double mouseX, double mouseY, double scrollX, double amount,
			CallbackInfoReturnable<Boolean> cir) {
		TreeTabs.onTreeScreenInput();
	}

	@Inject(method = "keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z", at = @At("HEAD"), cancellable = true)
	private void emitreetabs$keyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (TabUi.keyPressed(this, event.key(), event.scancode(), event.modifiers())) {
			cir.setReturnValue(true);
		}
	}
}
