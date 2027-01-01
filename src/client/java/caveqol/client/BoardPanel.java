package caveqol.client;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * La scoreboard fatta a riquadri: titolo, livello Mining, pet, party e obiettivi
 * (righe "mining", "pet", "party", "obj" di qolBoard in qol_panels.sk). All'inizio
 * sono uniti a destra (Config.attachBoard); la scoreboard vera non si disegna più.
 */
abstract class BoardPanel extends Panel {
	private static final int MIN_WIDTH = 150;
	private static final int BAR = 0xFF2E2E35;
	private static final int LINE = 11;
	/** Il server manda i riquadri: solo allora sparisce la scoreboard vera. */
	private static boolean received;

	private final Supplier<Config.Spot> spot;

	private BoardPanel(String id, Supplier<Config.Spot> spot) {
		super(id, switch (id) {
			case "mining" -> SettingsScreen.MINING;
			case "pet" -> SettingsScreen.PET;
			case "party" -> SettingsScreen.PARTY;
			case "objectives" -> SettingsScreen.OBJECTIVES;
			default -> SettingsScreen.BOARD;
		});
		this.spot = spot;
	}

	/** La scoreboard vera va nascosta? */
	static boolean hidesSidebar() {
		return received && Config.get().boardPanels;
	}

	@Override
	protected Config.Spot spot() {
		return spot.get();
	}

	@Override
	protected void reset() {
		received = false;
	}

	@Override
	protected boolean measure(Font font, boolean settings) {
		if (!Config.get().boardPanels || !settings && !received) {
			return false;
		}
		w = MIN_WIDTH;
		return rows(font, settings);
	}

	/** Come measure, con w già alla larghezza minima. */
	protected abstract boolean rows(Font font, boolean settings);

	void handle(String line) {
		received = true;
		read(line.trim());
	}

	protected void read(String line) {
	}

	private static String number(long n) {
		return NumberFormat.getIntegerInstance(Locale.US).format(n);
	}

	/** Titolo con l'icona e, a destra, un testo grigio. */
	protected void title(GuiGraphicsExtractor g, Font font, ItemStack icon, Component title, String side, int line) {
		g.item(icon, 4, 3);
		g.text(font, title, TEXT, 7, WHITE, true);
		g.text(font, side, w - 5 - font.width(side), 7, GRAY, true);
		Look.fill(g, 4, 21, w - 4, 22, line);
	}

	/** Livello con la barra: Mining e pet. */
	private abstract static class Level extends BoardPanel {
		protected int color;
		protected long done;
		/** 0 = livello massimo */
		protected long total;

		Level(String id, Supplier<Config.Spot> spot, int color) {
			super(id, spot);
			this.color = color;
		}

		protected abstract Component name(boolean example);

		protected abstract ItemStack icon();

		/** Nelle impostazioni, senza dati, si vede un esempio. */
		private boolean example;

		private long done() {
			return example ? 8420 : done;
		}

		private long total() {
			return example ? 15000 : total;
		}

		private String percent() {
			return total() <= 0 ? "MAX" : Math.floor(Math.min(1, done() / (double) total()) * 1000) / 10 + "%";
		}

		private String count() {
			return total() <= 0 ? "Max level reached" : number(done()) + "/" + number(total());
		}

		@Override
		protected boolean rows(Font font, boolean settings) {
			example = name(false) == null;
			if (example && !settings) {
				return false;
			}
			w = Math.max(w, TEXT + font.width(name(example)) + 10 + font.width(percent()) + 5);
			w = Math.max(w, 5 + font.width(count()) + 5);
			h = HEAD + 18;
			return true;
		}

		@Override
		protected void content(GuiGraphicsExtractor g, Font font, int line) {
			title(g, font, icon(), name(example), percent(), line);
			int right = w - 5;
			int filled = total() <= 0 ? right - 5 : (int) Math.min(right - 5, (right - 5) * done() / total());
			Look.bar(g, 5, HEAD, right - 5, 3, filled / (double) (right - 5), BAR, color);
			g.text(font, count(), 5, HEAD + 6, GRAY, true);
		}
	}

	static BoardPanel title() {
		return new BoardPanel("board", () -> Config.get().board) {
			// il colore segreto che lo shader del nostro pack anima (Ghiaccio)
			private final Component text = Component.literal("⛏ CAVE 8237 ⛏").withStyle(s -> s.withBold(true).withColor(0x55FFFE));

			@Override
			protected boolean rows(Font font, boolean settings) {
				h = 22;
				return true;
			}

			@Override
			protected void content(GuiGraphicsExtractor g, Font font, int line) {
				g.text(font, text, (w - font.width(text)) / 2, 7, WHITE, true);
			}

			@Override
			protected void clicked(int button) {
				command("menu");
			}
		};
	}

	static BoardPanel mining() {
		return new Level("mining", () -> Config.get().mining, 0xFFFFAA00) {
			private String level;
			/** Con la canna in mano: il livello Fishing. */
			private boolean fishing;

			@Override
			protected Component name(boolean example) {
				return example ? Component.literal("Mining XII") : level == null ? null : Component.literal((fishing ? "Fishing " : "Mining ") + level);
			}

			@Override
			protected ItemStack icon() {
				return fishing ? PinData.model(Items.FISHING_ROD, "fishrod_driftwood") : PinData.model(Items.STONE_PICKAXE, "guide_mining");
			}

			@Override
			protected void read(String line) {
				String[] p = line.split("\\|");
				level = p[0];
				done = (long) Double.parseDouble(p[1]);
				total = (long) Double.parseDouble(p[2]);
				fishing = p.length > 3 && p[3].equals("fishing");
				color = fishing ? 0xFF3CBED2 : 0xFFFFAA00;
			}

			@Override
			protected void reset() {
				super.reset();
				level = null;
				fishing = false;
				color = 0xFFFFAA00;
			}

			@Override
			protected void clicked(int button) {
				menu("Skill Levels", "skills");
			}
		};
	}

	static BoardPanel pet() {
		return new Level("pet", () -> Config.get().pet, 0xFFFF7AC8) {
			private Component name;
			private String icon = "";

			@Override
			protected Component name(boolean example) {
				return example ? PinData.legacy("&7[Lvl 24] &aZombie") : name;
			}

			@Override
			protected ItemStack icon() {
				ItemStack stack = PinData.item(icon);
				return stack.isEmpty() ? new ItemStack(Items.ZOMBIE_HEAD) : stack;
			}

			@Override
			protected void read(String line) {
				String[] p = line.split("\\|");
				if (p.length < 4) {
					name = null;
					return;
				}
				icon = p[0];
				name = PinData.legacy(p[1]);
				done = (long) Double.parseDouble(p[2]);
				total = (long) Double.parseDouble(p[3]);
			}

			@Override
			protected void reset() {
				super.reset();
				name = null;
				icon = "";
			}

			@Override
			protected void clicked(int button) {
				menu("Pets", "pets");
			}
		};
	}

	private record Member(boolean leader, String health, String name) {
	}

	static BoardPanel party() {
		return new BoardPanel("party", () -> Config.get().party) {
			private static final int RED = 0xFFFF5555;
			private static final int GOLD = 0xFFFFAA00;
			private final List<Member> example = List.of(new Member(true, "10❤", "Steve"), new Member(false, "7.5❤", "Alex"));
			private List<Member> members = List.of();
			private List<Member> shown = List.of();

			@Override
			protected boolean rows(Font font, boolean settings) {
				shown = members.isEmpty() && settings ? example : members;
				for (Member m : shown) {
					w = Math.max(w, 16 + font.width(m.name()) + 10 + font.width(m.health()) + 5);
				}
				h = HEAD + shown.size() * LINE + 2;
				return !shown.isEmpty();
			}

			@Override
			protected void content(GuiGraphicsExtractor g, Font font, int line) {
				title(g, font, PinData.model(Items.CAKE, "menu_party"), Component.literal("Party"), shown.size() + "/5", line);
				int yy = HEAD;
				for (Member m : shown) {
					g.text(font, m.leader() ? "★" : "-", 5, yy, m.leader() ? GOLD : GRAY, true);
					g.text(font, m.name(), 16, yy, WHITE, true);
					g.text(font, m.health(), w - 5 - font.width(m.health()), yy, RED, true);
					yy += LINE;
				}
			}

			@Override
			protected void read(String line) {
				List<Member> now = new ArrayList<>();
				for (String part : line.split(" ;; ")) {
					String[] p = part.split("\\|", 3);
					if (p.length == 3) {
						now.add(new Member(p[0].equals("1"), p[1] + "❤", p[2]));
					}
				}
				members = List.copyOf(now);
			}

			@Override
			protected void reset() {
				super.reset();
				members = List.of();
			}

			@Override
			protected void clicked(int button) {
				command("party list");
			}
		};
	}

	static BoardPanel objectives() {
		return new BoardPanel("objectives", () -> Config.get().objectives) {
			private final List<Component> example = List.of(PinData.legacy("&eMine &f100 Coal &7(37/100)"), PinData.legacy("&eCraft a &fCoal Pickaxe"));
			private String title = "Objectives";
			private String side = "";
			private List<Component> lines = List.of();
			private List<Component> shown = List.of();

			@Override
			protected boolean rows(Font font, boolean settings) {
				shown = lines.isEmpty() && settings ? example : lines;
				w = Math.max(w, TEXT + font.width(title) + 10 + font.width(side) + 5);
				for (Component c : shown) {
					w = Math.max(w, 5 + font.width(c) + 5);
				}
				h = HEAD + shown.size() * LINE + 2;
				return !shown.isEmpty();
			}

			@Override
			protected void content(GuiGraphicsExtractor g, Font font, int line) {
				title(g, font, PinData.model(Items.COMPASS, "guide_menu"), Component.literal(title), side, line);
				int yy = HEAD;
				for (Component c : shown) {
					g.text(font, c, 5, yy, WHITE, true);
					yy += LINE;
				}
			}

			@Override
			protected void read(String line) {
				List<Component> now = new ArrayList<>();
				String[] parts = line.split(" ;; ");
				String[] head = parts[0].split("\\|", 2);
				if (head.length == 2) {
					title = head[0];
					side = head[1];
					for (int i = 1; i < parts.length; i++) {
						now.add(PinData.legacy(parts[i]));
					}
				}
				lines = List.copyOf(now);
			}

			@Override
			protected void reset() {
				super.reset();
				lines = List.of();
			}

			@Override
			protected void clicked(int button) {
				command("guide");
			}
		};
	}
}
