package caveqol.client;

import caveqol.client.mixin.BossHealthOverlayAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Bussola in alto: un pixel per grado, con l'icona del posto scelto nel Fast
 * Travel (riga "nav" di qol_panels.sk). Sta sotto alle boss bar.
 */
public final class Compass {
	/** Config.compass */
	static final String[] MODES = {"With a Place", "Always", "Off"};
	/** Metà larghezza, senza il pixel al centro. */
	private static final int HALF = 103;
	private static final int H = 18;
	private static final int LETTER = 0xFFC8C8D0;
	private static final int DOT = 0xFF8C8C96;
	private static final String[] NAMES = {"S", "W", "N", "E"};

	private record Place(String icon, double x, double y, double z, Component name) {
	}

	private static Place place;

	private Compass() {
	}

	static void reset() {
		place = null;
	}

	/** Il posto indicato adesso è questo? L'icona si chiama "nv_<posto>" (qolNav). */
	static boolean shows(String key) {
		return place != null && place.icon().equals("nv_" + key);
	}

	/** "icona|x|y|z|nome" o "-" */
	static void handle(String line) {
		String[] p = line.split("\\|", 5);
		place = p.length < 5 ? null : new Place(p[0], Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]), PinData.legacy(p[4]));
	}

	private static int seenX;
	private static int seenY;
	private static long seen;

	/** Il punto è sulla bussola appena disegnata? */
	static boolean over(double mx, double my) {
		return System.currentTimeMillis() - seen < 200 && mx >= seenX && my >= seenY && mx < seenX + HALF * 2 + 3 && my < seenY + H;
	}

	static void draw(GuiGraphicsExtractor g, boolean settings) {
		Minecraft mc = Minecraft.getInstance();
		int mode = Config.get().compass;
		if (mc.player == null || mode == 2 || !CaveQol.onCaveServer()) {
			return;
		}
		Place to = place;
		if (to == null && settings) {
			// esempio nelle impostazioni: un posto a sud-ovest
			to = new Place("#gold", mc.player.getX() - 80, mc.player.getY(), mc.player.getZ() + 95, PinData.legacy("&fGold Zone"));
		}
		if (to == null && mode == 0) {
			return;
		}
		Font font = mc.font;
		int cx = g.guiWidth() / 2;
		int bars = ((BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay()).caveqol$events().size();
		int y = bars == 0 ? 4 : Math.min(2 + 19 * bars, g.guiHeight() / 3 + 8);
		int left = cx - HALF - 1;
		seenX = left;
		seenY = y;
		seen = System.currentTimeMillis();
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().translate(left, y);
		Dock.frame(g, HALF * 2 + 3, H, false, 0, 0);
		g.pose().popMatrix();
		float yaw = mc.player.getViewYRot(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		int at = Integer.MIN_VALUE;
		double dx = 0;
		double dz = 0;
		if (to != null) {
			dx = to.x() - mc.player.getX();
			dz = to.z() - mc.player.getZ();
			float turn = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - yaw);
			// fuori dalla bussola resta sul bordo, dalla parte in cui girarsi
			at = Math.clamp(Math.round(turn), -HALF + 9, HALF - 9);
		}
		for (int angle = 0; angle < 360; angle += 30) {
			int px = Math.round(Mth.wrapDegrees(angle - yaw));
			boolean letter = angle % 90 == 0;
			if (Math.abs(px) > HALF - 4 || to != null && Math.abs(px - at) < (letter ? 13 : 10)) {
				continue;
			}
			// verso i bordi sbiadisce
			int alpha = (int) (255 * Math.clamp((HALF - Math.abs(px)) / 30f, 0.15f, 1f)) << 24;
			if (letter) {
				String name = NAMES[angle / 90];
				g.text(font, name, cx + px - (font.width(name) - 1) / 2, y + 5, LETTER & 0xFFFFFF | alpha, true);
			} else {
				g.fill(cx + px, y + 11, cx + px + 1, y + 12, DOT & 0xFFFFFF | alpha);
			}
		}
		// dove si sta guardando
		g.fill(cx, y + H - 3, cx + 1, y + H - 1, 0xFFFFFFFF);
		if (to == null) {
			return;
		}
		ItemStack icon = to.icon().equals("#gold") ? new ItemStack(Items.GOLD_INGOT) : PinData.item(to.icon());
		g.item(icon, cx + at - 8, y + 1);
		String blocks = (int) Math.sqrt(dx * dx + dz * dz) + " blocks";
		int wide = Math.max(font.width(to.name()), font.width(blocks));
		int mid = Math.clamp(cx + at, left + wide / 2, left + HALF * 2 + 3 - wide / 2);
		g.text(font, to.name(), mid - font.width(to.name()) / 2, y + H + 3, 0xFFFFFFFF, true);
		g.text(font, blocks, mid - font.width(blocks) / 2, y + H + 13, 0xFFC8C8D0, true);
	}
}
