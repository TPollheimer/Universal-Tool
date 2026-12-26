package at.tpollheimer.universaltool.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import at.tpollheimer.universaltool.record.Recorder;
import at.tpollheimer.universaltool.tree.TreeHelper;

/** Tells the recorder and the tree helper about blocks that changed (they keep only logs). */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
	@Inject(method = "sendBlockUpdated", at = @At("HEAD"))
	private void universaltool$block(BlockPos pos, BlockState before, BlockState after, int flags, CallbackInfo ci) {
		if (Recorder.running()) Recorder.onBlock(pos.immutable(), before, after);
		TreeHelper.onBlock(pos, before, after);
	}
}
