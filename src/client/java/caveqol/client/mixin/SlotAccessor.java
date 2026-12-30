package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.inventory.Slot;

/** La schermata dei PV sposta le caselle dell'inventario sotto alla griglia. */
@Mixin(Slot.class)
public interface SlotAccessor {
	@Mutable
	@Accessor("x")
	void caveqol$x(int x);

	@Mutable
	@Accessor("y")
	void caveqol$y(int y);
}
