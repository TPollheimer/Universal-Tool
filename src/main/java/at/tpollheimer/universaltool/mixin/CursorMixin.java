package at.tpollheimer.universaltool.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import at.tpollheimer.universaltool.util.CursorCenter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

/** Menus open with the cursor in the middle: see {@link CursorCenter}. */
@Mixin(MouseHandler.class)
public abstract class CursorMixin {
	@Shadow
	private double xpos;
	@Shadow
	private double ypos;
	@Shadow
	private boolean mouseGrabbed;
	@Shadow
	@Final
	private Minecraft minecraft;
	@Unique
	private boolean universaltool$wasGrabbed;

	@Inject(method = "releaseMouse", at = @At("HEAD"))
	private void universaltool$beforeRelease(CallbackInfo ci) {
		universaltool$wasGrabbed = mouseGrabbed;
	}

	@Inject(method = "releaseMouse", at = @At("RETURN"))
	private void universaltool$afterRelease(CallbackInfo ci) {
		if (universaltool$wasGrabbed && !mouseGrabbed) CursorCenter.released(minecraft);
	}

	/** Movement that lands right after a menu opened is from before it: keep the cursor in the middle. 26.3: onMove(window, x, y, dx, dy). */
	@Inject(method = "onMove(JDDDD)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void universaltool$dropLateMovement(long window, double x, double y, double dx, double dy, CallbackInfo ci) {
		universaltool$drop(ci);
	}

	/** The same on 26.2: onMove(window, x, y). */
	@Inject(method = "onMove(JDD)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void universaltool$dropLateMovementOld(long window, double x, double y, CallbackInfo ci) {
		universaltool$drop(ci);
	}

	@Unique
	private void universaltool$drop(CallbackInfo ci) {
		if (mouseGrabbed || !CursorCenter.holding()) return;
		xpos = CursorCenter.centerX(minecraft);
		ypos = CursorCenter.centerY(minecraft);
		CursorCenter.recenter(minecraft);
		ci.cancel();
	}
}
