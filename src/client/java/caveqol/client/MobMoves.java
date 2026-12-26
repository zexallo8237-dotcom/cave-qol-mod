package caveqol.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Mosse dei mob Epic e Legendary (mob_moves.sk): il server disegna la zona rossa e
 * quello che viene lanciato, qui si muove il modello. La riga è "move <uuid>
 * <mossa> <tick di avviso> <tick della mossa>".
 */
final class MobMoves {
	private static final List<String> NAMES = List.of("slam", "charge", "fireball", "static", "fuse", "trident", "gems", "crystals", "rain", "beam",
			"spikes", "whirl", "sweep", "boulder", "breath", "steps", "leap", "cross", "orbs", "blink", "cage", "hook", "cannon", "twins", "halves", "crescent");
	/** Tick per tornare alla posa normale. */
	private static final float BACK = 6;
	private static final Map<UUID, MobMoves> ACTIVE = new HashMap<>();

	private final String name;
	private final float warn;
	private final float act;
	private final long start = System.nanoTime();

	private MobMoves(String name, float warn, float act) {
		this.name = name;
		this.warn = warn;
		this.act = act;
	}

	static void reset() {
		ACTIVE.clear();
	}

	static void handle(String line) {
		String[] p = line.trim().split(" ");
		if (p.length < 4 || !NAMES.contains(p[1])) {
			return;
		}
		try {
			ACTIVE.values().removeIf(m -> m.time() >= m.warn + m.act + BACK);
			ACTIVE.put(UUID.fromString(p[0]), new MobMoves(p[1], Math.max(1, Integer.parseInt(p[2])), Math.max(1, Integer.parseInt(p[3]))));
		} catch (IllegalArgumentException e) {
			CaveQol.LOGGER.warn("Riga move non valida: {}", line);
		}
	}

	/** La mossa in corso di questo mob, o null. */
	static MobMoves of(UUID id) {
		MobMoves m = ACTIVE.get(id);
		return m == null || m.time() >= m.warn + m.act + BACK ? null : m;
	}

	private float time() {
		return (System.nanoTime() - start) / 5e7f;
	}

	private static float ease(float p) {
		float c = 1 - Math.clamp(p, 0f, 1f);
		return 1 - c * c * c;
	}

	private static float sin(double x) {
		return (float) Math.sin(x);
	}

	/** L'arma o le gemme che in questo momento sono in volo (gli ultimi cubetti del modello). */
	boolean hides(int i, int parts) {
		float t = time();
		int last = switch (name) {
			case "trident", "sweep", "hook" -> t >= warn && t < warn + act ? 5 : 0;
			case "gems" -> t < warn + act ? 4 : 0;
			default -> 0;
		};
		return i >= parts - last;
	}

	/** Angolo di un gruppo di cubetti: x è quello della posa normale. */
	float angle(String group, float x) {
		float t = time();
		float w = Math.min(1, t / warn);
		float a = (t - warn) / act;
		float pose = pose(group, w, Math.clamp(a, 0, 1), a > 0, t);
		if (Float.isNaN(pose)) {
			return x;
		}
		float back = Math.clamp((t - warn - act) / BACK, 0f, 1f);
		return pose + (x - pose) * back;
	}

	private float pose(String group, float w, float a, boolean hit, float t) {
		boolean left = group.equals("w1");
		boolean right = group.equals("w2");
		boolean arm = left || right;
		switch (name) {
			case "slam" -> {
				if (arm) {
					return hit ? -50 * (1 - ease(a * 1.4f - 0.4f)) : -170 * ease(w * 1.4f);
				}
			}
			case "fireball" -> {
				if (arm) {
					return hit ? -165 + 125 * ease(a * 3) : -165 * ease(w * 1.5f);
				}
			}
			case "charge" -> {
				float down = ease(w * 3);
				switch (group) {
					case "hd" -> {
						return 28 * down;
					}
					case "w1", "w2" -> {
						return 40 * down;
					}
					case "l1" -> {
						return hit ? 42 * sin(t * 1.3) * (1 - ease(a * 8 - 7)) : 24 * sin(w * 20) * down;
					}
					case "l2" -> {
						return hit ? -42 * sin(t * 1.3) * (1 - ease(a * 8 - 7)) : 0;
					}
					default -> {
					}
				}
			}
			case "static" -> {
				if (arm) {
					return hit ? -60 * (1 - ease(a * 4)) : -60 * w + 4 * w * sin(t * 2.4 + (left ? 0 : 2));
				}
			}
			case "fuse" -> {
				if (arm) {
					// tre lanci, uno ogni 7 tick, un braccio alla volta
					float n = (t - 1) / 7;
					boolean mine = (int) n % 2 == (right ? 0 : 1);
					return n >= 0 && n < 3 && mine ? -130 * sin((n % 1) * Math.PI) : 0;
				}
			}
			case "trident" -> {
				if (right) {
					return hit ? a < 0.75f ? -150 + 130 * ease(a * 5) : -20 - 50 * ease((a - 0.75f) * 4) : -150 * ease(w * 1.4f);
				}
				return left ? 20 * w * (1 - a) : Float.NaN;
			}
			case "gems" -> {
				if (arm) {
					return hit ? -70 + (right ? 40 : 60) * ease(a * 3) : -70 * ease(w * 1.3f);
				}
			}
			case "crystals" -> {
				if (right) {
					return hit ? -150 + 168 * ease(a * 6) : -150 * ease(w * 1.4f);
				}
				return left ? -20 * w : Float.NaN;
			}
			case "rain" -> {
				if (right) {
					return -110 * sin(Math.min(1, w) * Math.PI);
				}
				return left ? -20 * w * (1 - a) : Float.NaN;
			}
			case "beam" -> {
				// lo scettro in avanti: il raggio parte dal suo cristallo (moveBeam in mob_moves.sk)
				if (right) {
					return 34 * ease(w * 2.5f);
				}
				return left ? 0 : Float.NaN;
			}
			case "sweep" -> {
				if (arm) {
					return (right ? -80 : -35) * ease(w * 1.5f);
				}
			}
			case "boulder" -> {
				if (arm) {
					return hit ? -170 + 130 * ease(a * 4) : -170 * ease(w * 1.6f);
				}
			}
			case "breath" -> {
				if (arm) {
					return 30 * ease(w * 2);
				}
				if (group.equals("hd")) {
					return hit ? 6 : -14 * w;
				}
			}
			case "steps" -> {
				if (right) {
					return a < 0.9f ? -150 * ease(w * 1.5f) : -150 + 150 * (a - 0.9f) * 10;
				}
			}
			case "leap" -> {
				if (arm) {
					return !hit ? -60 * w : a < 0.82f ? -60 - 100 * ease(a * 5) : -160 + 120 * ease((a - 0.82f) * 6);
				}
				if (hit && a < 0.95f) {
					return group.equals("l1") ? 30 : group.equals("l2") ? -20 : Float.NaN;
				}
			}
			case "cross" -> {
				if (arm) {
					return -90 * ease(w * 1.5f);
				}
			}
			case "orbs" -> {
				if (arm) {
					return hit ? -120 + 120 * ease(a * 2 - 0.6f) : -120 * ease(w * 1.5f);
				}
			}
			case "blink" -> {
				if (right) {
					return hit ? -150 + 170 * ease(a * 3) : -150 * ease(w * 1.5f);
				}
			}
			case "cage" -> {
				if (right) {
					return hit ? -150 + 168 * ease(a * 4) : -150 * ease(w * 4);
				}
			}
			case "hook" -> {
				if (right) {
					return hit ? -150 + 70 * ease(a * 6) + 40 * a : -150 * ease(w * 1.4f);
				}
			}
			case "cannon" -> {
				// il corno si alza mentre si carica, poi il contraccolpo
				if (group.equals("hd")) {
					return hit ? 12 * (1 - ease(a * 2)) - 4 : -16 * ease(w * 1.5f);
				}
			}
			case "twins" -> {
				if (arm) {
					return hit ? -100 + 100 * ease(a) : -100 * ease(w * 4) + 6 * sin(t * 0.5 + (left ? 0 : 2));
				}
			}
			case "halves" -> {
				// due colpi: prima un braccio, poi l'altro (17 tick dopo il primo)
				if (left) {
					return hit ? -30 * (1 - ease(a * 2)) : -150 * ease(w * 1.5f);
				}
				if (right) {
					return !hit ? 0 : a < 0.81f ? -150 * ease(a * 2) : -150 + 130 * ease((a - 0.81f) * 6);
				}
			}
			case "crescent" -> {
				if (left) {
					return hit ? -150 + 140 * ease(a * 3) : -150 * ease(w * 1.5f);
				}
				return right ? -15 * w * (1 - a) : Float.NaN;
			}
			default -> {
			}
		}
		return Float.NaN;
	}
}
