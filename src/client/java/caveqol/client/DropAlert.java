package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Avviso dei drop rari (righe "drop" di qol_panels.sk): grande al centro o piccolo nell'angolo. */
public final class DropAlert {
	static final String[] STYLES = {"By Rarity", "Center", "Corner"};
	static final String[] CORNERS = {"Bottom Right", "Bottom Left", "Top Left", "Top Right"};
	static final String[] RARITIES = {"Uncommon", "Rare", "Epic", "Legendary"};
	private static final int[] COLORS = {0xFF55FF55, 0xFF5555FF, 0xFFCC55FF, 0xFFFFAA00};
	private static final int LEGENDARY = 3;
	private static final long TIME = 3500;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFA5A5AF;
	private static final int BACK = 0xD20E0E12;

	private static final class Alert {
		final ItemStack stack;
		final int rarity;
		/** 0 = aspetta il suo turno al centro */
		long end;

		Alert(ItemStack stack, int rarity) {
			this.stack = stack;
			this.rarity = rarity;
		}
	}

	private static final List<Alert> ALERTS = new ArrayList<>();

	private DropAlert() {
	}

	static void reset() {
		ALERTS.clear();
	}

	/** "<rarità> <chiave>" */
	static void handle(String line) {
		String[] p = line.split(" ", 2);
		int rarity = 0;
		for (int i = 0; i < RARITIES.length; i++) {
			if (RARITIES[i].equalsIgnoreCase(p[0])) {
				rarity = i;
			}
		}
		ItemStack stack = PinData.item(p[1].trim());
		Config config = Config.get();
		if (!config.dropAlerts || rarity < config.dropRarity || stack.isEmpty()) {
			return;
		}
		ALERTS.add(new Alert(stack, rarity));
	}

	private static boolean center(int rarity) {
		return Config.get().dropStyle == 1 || Config.get().dropStyle == 0 && rarity == LEGENDARY;
	}

	static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (Dock.screen() instanceof SettingsScreen) {
			// esempi, solo nella loro scheda
			if (SettingsScreen.tab() == SettingsScreen.DROPS && Config.get().dropAlerts) {
				Alert gear = new Alert(PinData.named(PinData.model(Items.PLAYER_HEAD, "rusted_gear"), "Rusted Gear"), LEGENDARY);
				if (Config.get().dropStyle != 2) {
					big(g, mc.font, gear);
				}
				if (Config.get().dropStyle != 1) {
					small(g, mc.font, Config.get().dropStyle == 2 ? gear : new Alert(PinData.named(PinData.model(Items.BONE, "charred_bone"), "Charred Bone"), 1), 0);
				}
			}
			return;
		}
		long now = System.currentTimeMillis();
		ALERTS.removeIf(a -> a.end > 0 && a.end < now);
		boolean busy = false;
		int corner = 0;
		for (Alert a : List.copyOf(ALERTS)) {
			boolean center = center(a.rarity);
			if (center ? busy : corner >= 3) {
				continue;
			}
			if (a.end == 0) {
				a.end = now + TIME;
				if (Config.get().dropSound) {
					mc.getSoundManager().play(SimpleSoundInstance.forUI(a.rarity == LEGENDARY ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP,
							a.rarity == LEGENDARY ? 1f : 1.6f, 0.5f));
				}
			}
			if (center) {
				busy = true;
				big(g, mc.font, a);
			} else {
				small(g, mc.font, a, corner++);
			}
		}
	}

	/** Il riquadro è largo quanto la scritta più lunga. */
	private static void big(GuiGraphicsExtractor g, Font font, Alert a) {
		Component title = Component.literal(RARITIES[a.rarity].toUpperCase() + " DROP").withStyle(s -> s.withBold(true));
		Component name = a.stack.getHoverName();
		int w = 14 + 32 + 12 + Math.max(font.width(title), font.width(name)) + 14;
		int h = 48;
		int x = (g.guiWidth() - w) / 2;
		// nelle impostazioni sopra alla finestra
		int y = Dock.screen() instanceof SettingsScreen ? 6 : g.guiHeight() / 5;
		g.nextStratum();
		g.fill(x, y, x + w, y + h, BACK);
		g.outline(x, y, w, h, COLORS[a.rarity]);
		g.pose().pushMatrix();
		g.pose().translate(x + 14, y + 8);
		g.pose().scale(2, 2);
		g.item(a.stack, 0, 0);
		g.pose().popMatrix();
		g.text(font, title, x + 58, y + 12, COLORS[a.rarity], true);
		g.text(font, name, x + 58, y + 27, WHITE, true);
	}

	private static void small(GuiGraphicsExtractor g, Font font, Alert a, int index) {
		Component name = a.stack.getHoverName();
		String title = RARITIES[a.rarity] + " drop";
		int w = 28 + Math.max(font.width(name), font.width(title)) + 8;
		int h = 26;
		int corner = Config.get().dropCorner;
		boolean left = corner == 1 || corner == 2;
		boolean top = corner >= 2;
		int x = left ? 6 : g.guiWidth() - 6 - w;
		// in basso a sinistra resta sopra alla chat aperta di poche righe
		int y = top ? 6 + index * (h + 4) : g.guiHeight() - (left ? 60 : 36) - h - index * (h + 4);
		// mai sopra a un riquadro
		int moved = Dock.free(x, top ? 6 : g.guiHeight() - (left ? 60 : 36) - h, w, h, top);
		y = top ? Math.max(y, moved + index * (h + 4)) : Math.min(y, moved - index * (h + 4));
		g.nextStratum();
		g.fill(x, y, x + w, y + h, BACK);
		g.fill(x, y, x + 2, y + h, COLORS[a.rarity]);
		g.item(a.stack, x + 7, y + 5);
		g.text(font, name, x + 28, y + 4, COLORS[a.rarity], true);
		g.text(font, title, x + 28, y + 14, GRAY, true);
	}
}
