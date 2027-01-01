package caveqol.client;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Oggetti bloccati con il tasto L: non si gettano, non si scambiano e non
 * finiscono nel Trash. Il blocco vale per tutti gli oggetti con quella chiave
 * (item_id) e sta solo nella configurazione: negli oggetti non cambia niente,
 * quindi si impilano come prima.
 */
public final class ItemLock {
	private static final boolean JEI = FabricLoader.getInstance().isModLoaded("jei");
	/** L'inventario "fuori dalla finestra": lì si getta l'oggetto sul cursore. */
	private static final int OUTSIDE = -999;
	private static final int OFFHAND = 40;
	private static KeyMapping key;

	private ItemLock() {
	}

	static KeyMapping key() {
		return key;
	}

	static void register(KeyMapping.Category category) {
		key = CaveQol.key("lock_item", InputConstants.KEY_L, category);
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (active() && Dock.screen() instanceof AbstractContainerScreen<?> screen) {
				Slot slot = ((Hovered) screen).caveqol$hovered();
				if (slot != null && slot.getItem() == stack && slot.container instanceof Inventory && locked(stack)) {
					lines.add(Component.literal("§eLocked: §7can't be dropped,"));
					lines.add(Component.literal("§7traded or trashed. §e" + key.getTranslatedKeyMessage().getString() + " §7to unlock."));
				}
			}
		});
	}

	/** Casella sotto il mouse (AbstractContainerScreenMixin). */
	public interface Hovered {
		Slot caveqol$hovered();

		/** Il menu: x, y, larghezza, altezza. */
		int[] caveqol$box();
	}

	private static boolean active() {
		return Config.get().itemLock && CaveQol.onCaveServer();
	}

	private static String id(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		String id = data == null ? "" : data.copyTag().getStringOr("item_id", "");
		return id.isEmpty() ? BuiltInRegistries.ITEM.getKey(stack.getItem()).toString() : id;
	}

	private static boolean locked(ItemStack stack) {
		List<String> list = Config.get().lockedItems;
		return !list.isEmpty() && !stack.isEmpty() && list.contains(id(stack));
	}

	/** @return true se il tasto è stato usato per bloccare o sbloccare */
	public static boolean pressed(KeyEvent event, Slot slot) {
		if (key == null || !key.matches(event) || !active() || slot == null || !slot.hasItem() || !(slot.container instanceof Inventory) || JEI && JeiLink.typing()) {
			return false;
		}
		String id = id(slot.getItem());
		List<String> list = Config.get().lockedItems;
		boolean on = !list.remove(id);
		if (on) {
			list.add(id);
		}
		Config.save();
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(on ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.IRON_DOOR_OPEN, on ? 1.6f : 1.8f, 0.4f));
		return true;
	}

	/** Puntino bianco in alto a sinistra; coordinate del menu. */
	public static void draw(GuiGraphicsExtractor g, AbstractContainerMenu menu) {
		if (Config.get().lockedItems.isEmpty() || !active()) {
			return;
		}
		g.nextStratum();
		for (Slot slot : menu.slots) {
			if (slot.isActive() && slot.container instanceof Inventory && locked(slot.getItem())) {
				g.fill(slot.x + 1, slot.y + 1, slot.x + 3, slot.y + 3, 0xFFF0F0F5);
				g.fill(slot.x + 1, slot.y + 3, slot.x + 3, slot.y + 4, 0xFF3C3C46);
			}
		}
	}

	/** Tasto per gettare fuori dai menu. */
	public static boolean stopsDrop(LocalPlayer player) {
		return active() && locked(player.getInventory().getSelectedItem()) && warn();
	}

	/** Un clic in un menu che farebbe perdere un oggetto bloccato. */
	public static boolean stops(AbstractContainerMenu menu, int slot, int button, ContainerInput input) {
		if (Config.get().lockedItems.isEmpty() || !active()) {
			return false;
		}
		if (slot == OUTSIDE) {
			return input != ContainerInput.QUICK_CRAFT && locked(menu.getCarried()) && warn();
		}
		if (slot < 0 || slot >= menu.slots.size()) {
			return false;
		}
		Slot at = menu.slots.get(slot);
		boolean mine = at.container instanceof Inventory;
		if (input == ContainerInput.THROW) {
			return mine && locked(at.getItem()) && warn();
		}
		Screen screen = Dock.screen();
		String title = screen == null ? "" : screen.getTitle().getString().replaceAll("§.", "");
		if (!title.equals("Trash") && !title.startsWith("Trade with ")) {
			return false;
		}
		if (mine) {
			// qui si può anche solo spostare un oggetto nel proprio inventario, ma non con shift
			boolean trade = !title.equals("Trash");
			return (trade || input == ContainerInput.QUICK_MOVE) && locked(at.getItem()) && warn();
		}
		if (input == ContainerInput.SWAP) {
			Inventory inventory = Minecraft.getInstance().player.getInventory();
			return (button >= 0 && button < 9 || button == OFFHAND) && locked(inventory.getItem(button)) && warn();
		}
		return locked(menu.getCarried()) && warn();
	}

	private static boolean warn() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.hud.setOverlayMessage(Component.literal("§cThis item is locked! §7Hover it and press §e" + key.getTranslatedKeyMessage().getString() + " §7to unlock it."), false);
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f, 0.6f));
		return true;
	}
}
