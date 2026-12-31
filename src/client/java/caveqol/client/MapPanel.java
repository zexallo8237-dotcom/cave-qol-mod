package caveqol.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.Vec3;

/** Minimappa: la caverna intorno al giocatore, con la stessa texture e la stessa nebbia di MapScreen (CaveMap). */
public final class MapPanel extends Panel {
	/** Config.miniStyle, miniDirection e miniZoom */
	static final String[] STYLES = {"Title", "Compact", "Places"};
	static final String[] DIRECTIONS = {"Follow You", "North Up"};
	static final String[] ZOOMS = {"Far", "Normal", "Close"};
	private static final float[] SCALE = {0.6f, 1f, 1.6f};
	private static final int WIDE = 134;
	private static final int TILE = 0xFF1C1C22;
	private static final int DIM = 0xFF77777F;
	private static final int AQUA = 0xFF55DDFF;
	private static final int NEAREST = 3;

	MapPanel() {
		super("map", SettingsScreen.MINIMAP);
	}

	@Override
	protected Config.Spot spot() {
		return Config.get().miniMap;
	}

	@Override
	protected void reset() {
	}

	private static int style() {
		return Config.get().miniStyle;
	}

	private boolean titled() {
		return grouped || style() != 1;
	}

	/** Altezza della mappa. */
	private static int tall() {
		return style() == 2 ? 92 : 112;
	}

	private int top() {
		return titled() ? HEAD - 1 : 1;
	}

	private static int under() {
		return style() == 2 ? NEAREST * 12 + 4 : 14;
	}

	@Override
	boolean headed() {
		return titled();
	}

	@Override
	protected boolean measure(Font font, boolean settings) {
		if (!CaveMap.ready() || !CaveMap.here()) {
			return false;
		}
		w = WIDE;
		h = top() + tall() + under();
		return true;
	}

	@Override
	protected void clicked(int button) {
		command("travel");
	}

	@Override
	protected void content(GuiGraphicsExtractor g, Font font, int line) {
		Minecraft mc = Minecraft.getInstance();
		if (!CaveMap.ready() || mc.player == null) {
			return;
		}
		float part = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 me = mc.player.getPosition(part);
		CaveMap.Place zone = CaveMap.zone(me.x, me.z);
		String name = zone == null ? "Unexplored" : zone.name();
		int color = zone == null ? GRAY : 0xFF000000 | zone.color();
		if (titled()) {
			icon(g, "map", 4, 3);
			g.text(font, style() == 1 ? "Minimap" : name, TEXT, 7, style() == 1 ? WHITE : color, true);
			Look.fill(g, 4, 21, w - 4, 22, line);
		}
		map(g, me, mc.player.getViewYRot(part), 3, top(), w - 4, tall());
		int yy = top() + tall() + 4;
		if (style() == 2) {
			nearest(g, font, me, yy);
			return;
		}
		String at = mc.player.getBlockX() + ", " + (style() == 0 ? mc.player.getBlockY() + ", " : "") + mc.player.getBlockZ();
		if (style() == 1) {
			g.text(font, name, 6, yy, color, true);
			g.text(font, at, w - 4 - font.width(at), yy, GRAY, true);
		} else {
			g.text(font, at, 6, yy, GRAY, true);
		}
	}

	private void nearest(GuiGraphicsExtractor g, Font font, Vec3 me, int yy) {
		List<CaveMap.Place> list = new ArrayList<>(CaveMap.places);
		list.sort(Comparator.comparingDouble(p -> me.distanceToSqr(p.x(), p.y(), p.z())));
		for (CaveMap.Place p : list.subList(0, Math.min(NEAREST, list.size()))) {
			Look.fill(g, 6, yy, 13, yy + 7, 0xFF000000 | p.color());
			g.text(font, p.name(), 18, yy, WHITE, true);
			String far = (int) Math.sqrt(me.distanceToSqr(p.x(), p.y(), p.z())) + "m";
			g.text(font, far, w - 4 - font.width(far), yy, DIM, true);
			yy += 12;
		}
	}

	/** La mappa in un rettangolo (x, y, x1, alta "tall"), con il giocatore al centro. */
	private static void map(GuiGraphicsExtractor g, Vec3 me, float yaw, int x, int y, int x1, int tall) {
		int wide = x1 - x;
		boolean follow = Config.get().miniDirection == 0;
		float zoom = SCALE[Config.get().miniZoom];
		float angle = follow ? (float) -Math.toRadians(yaw + 180) : 0;
		float mx = x + wide / 2f;
		float my = y + tall / 2f;
		g.enableScissor(x, y, x1, y + tall);
		g.pose().pushMatrix();
		g.pose().translate(mx, my);
		g.pose().rotate(angle);
		// girata deve coprire anche gli angoli
		int half = follow ? (int) Math.ceil(Math.hypot(wide, tall) / 2) + 1 : Math.max(wide, tall) / 2 + 1;
		CaveMap.draw(g, -half, -half, 2 * half, 2 * half, zoom, me.x, me.z);
		g.pose().popMatrix();
		g.nextStratum();
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		List<CaveMap.Place> list = new ArrayList<>(CaveMap.places);
		list.sort(Comparator.comparingDouble(p -> Math.hypot(p.x() - me.x, p.z() - me.z)));
		List<float[]> done = new ArrayList<>();
		for (CaveMap.Place p : list) {
			double dx = (p.x() - me.x) * zoom;
			double dz = (p.z() - me.z) * zoom;
			float px = (float) (mx + dx * cos - dz * sin);
			float py = (float) (my + dx * sin + dz * cos);
			boolean tracked = Compass.shows(p.key());
			if (tracked) {
				// il posto della bussola resta sul bordo, dalla parte giusta
				float k = Math.min(1, Math.min((wide / 2f - 8) / Math.max(1, Math.abs(px - mx)), (tall / 2f - 8) / Math.max(1, Math.abs(py - my))));
				px = mx + (px - mx) * k;
				py = my + (py - my) * k;
			} else if (px < x - 7 || py < y - 7 || px > x1 + 7 || py > y + tall + 7) {
				continue;
			}
			float fx = px;
			float fy = py;
			// uno sopra l'altro si vede solo il più vicino
			if (!tracked && done.stream().anyMatch(d -> Math.abs(d[0] - fx) < 13 && Math.abs(d[1] - fy) < 13)) {
				continue;
			}
			done.add(new float[] {px, py});
			g.pose().pushMatrix();
			g.pose().translate(px, py);
			g.pose().scale(0.625f, 0.625f);
			Look.fill(g, -10, -10, 10, 10, 0xFF000000);
			Look.fill(g, -9, -9, 9, 9, tracked ? AQUA : 0xFF000000 | p.color());
			Look.fill(g, -8, -8, 8, 8, TILE);
			g.item(PinData.item(p.icon()), -8, -8);
			g.pose().popMatrix();
		}
		g.nextStratum();
		CaveMap.mates((mateX, mateZ, color) -> {
			double dx = (mateX - me.x) * zoom;
			double dz = (mateZ - me.z) * zoom;
			CaveMap.dot(g, (int) Math.round(mx + dx * cos - dz * sin), (int) Math.round(my + dx * sin + dz * cos), color);
		});
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().translate(mx, my);
		g.pose().scale(0.75f, 0.75f);
		g.pose().rotate((float) Math.toRadians(yaw + 180) + angle);
		MapScreen.arrow(g);
		g.pose().popMatrix();
		g.disableScissor();
	}
}
