package com.ipoteka;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.Random;
import java.util.UUID;

/**
 * Строит город «Ипотечинск» вокруг игрока. Работа раскладывается на очередь операций,
 * которая выполняется по несколько тысяч блоков за тик, чтобы сервер не лагал.
 *
 * Координаты внутри плана локальные: x на восток, z на юг, y = 0 это первый слой над землёй
 * (слой -1 это поверхность улицы).
 */
public final class CityBuilder {
    private static CityBuilder active;

    /** Город занимает квадрат от -R до R-1 по x и z. */
    private static final int R = 56;
    private static final int CLEAR_H = 56;
    private static final int BLOCKS_PER_TICK = 8000;

    private final ServerWorld world;
    private final BankState st;
    private final UUID owner;
    private final int ox, oy, oz;
    private final ArrayDeque<Op> queue = new ArrayDeque<>();
    private final Random rng = new Random(20261214L);

    private int budget;
    private long total;
    private long done;
    private int lastPct = -1;

    private interface Op {
        boolean step();
    }

    // ---------- запуск ----------

    public static String start(ServerWorld world, ServerPlayerEntity p, BankState st) {
        if (active != null) return "Город уже строится, подожди.";
        if (world.getRegistryKey() != World.OVERWORLD) return "Город можно строить только в Верхнем мире.";
        if (p.getBlockY() < world.getBottomY() + 8 || p.getBlockY() > world.getTopY() - CLEAR_H - 4) {
            return "Здесь слишком высоко или низко для города. Встань ближе к поверхности.";
        }
        CityBuilder b = new CityBuilder(world, p, st);
        b.plan();
        active = b;
        // Чтобы по ночам в пустых домах не плодились мобы
        world.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false, world.getServer());
        return null;
    }

    public static void tick(MinecraftServer server) {
        if (active != null) active.run();
    }

    private CityBuilder(ServerWorld world, ServerPlayerEntity p, BankState st) {
        this.world = world;
        this.st = st;
        this.owner = p.getUuid();
        this.ox = p.getBlockX();
        this.oy = p.getBlockY();
        this.oz = p.getBlockZ();
    }

    // ---------- выполнение очереди ----------

    private void run() {
        budget = BLOCKS_PER_TICK;
        while (budget > 0 && !queue.isEmpty()) {
            if (queue.peek().step()) queue.poll();
        }

        int pct = (int) (done * 100 / Math.max(1, total));
        ServerPlayerEntity p = world.getServer().getPlayerManager().getPlayer(owner);
        if (p != null && pct != lastPct && pct % 5 == 0) {
            lastPct = pct;
            p.sendMessage(Text.literal("Строительство Ипотечинска: " + pct + "%").formatted(Formatting.GOLD), true);
        }

        if (queue.isEmpty()) {
            st.markDirty();
            if (p != null) {
                p.sendMessage(Text.literal("Ипотечинск построен! Телепорт по городу: смартфон, раздел Такси.")
                        .formatted(Formatting.GREEN), false);
            }
            active = null;
        }
    }

    private final class BoxOp implements Op {
        final int x1, y1, z1, x2, y2, z2;
        final BlockState state;
        int x, y, z;

        BoxOp(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
            this.x2 = x2;
            this.y2 = y2;
            this.z2 = z2;
            this.state = state;
            this.x = x1;
            this.y = y1;
            this.z = z1;
        }

        @Override
        public boolean step() {
            BlockPos.Mutable pos = new BlockPos.Mutable();
            while (budget > 0) {
                pos.set(x, y, z);
                world.setBlockState(pos, state, Block.NOTIFY_LISTENERS);
                budget--;
                done++;
                if (++x > x2) {
                    x = x1;
                    if (++z > z2) {
                        z = z1;
                        if (++y > y2) return true;
                    }
                }
            }
            return false;
        }
    }

    private final class CmdOp implements Op {
        final int x, z;
        final String command;

        CmdOp(int x, int z, String command) {
            this.x = x;
            this.z = z;
            this.command = command;
        }

        @Override
        public boolean step() {
            world.getChunk(x >> 4, z >> 4);
            MinecraftServer server = world.getServer();
            server.getCommandManager().executeWithPrefix(
                    server.getCommandSource().withWorld(world).withSilent(), command);
            budget--;
            done++;
            return true;
        }
    }

    private final class SpawnOp implements Op {
        final double x, y, z;

        SpawnOp(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean step() {
            VillagerEntity v = EntityType.VILLAGER.create(world);
            if (v != null) {
                v.refreshPositionAndAngles(x, y, z, rng.nextInt(360), 0f);
                v.setCustomName(Text.literal("Прохожий"));
                v.setPersistent();
                world.spawnEntity(v);
            }
            budget--;
            done++;
            return true;
        }
    }

    // ---------- примитивы (локальные координаты) ----------

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2);
        int ay = Math.min(y1, y2), by = Math.max(y1, y2);
        int az = Math.min(z1, z2), bz = Math.max(z1, z2);
        queue.add(new BoxOp(ox + ax, oy + ay, oz + az, ox + bx, oy + by, oz + bz, s));
        total += (long) (bx - ax + 1) * (by - ay + 1) * (bz - az + 1);
    }

    private void set(int x, int y, int z, BlockState s) {
        fill(x, y, z, x, y, z, s);
    }

    private void sign(int lx, int y, int lz, Direction facing, String... lines) {
        StringBuilder sb = new StringBuilder("setblock ");
        sb.append(ox + lx).append(' ').append(oy + y).append(' ').append(oz + lz);
        sb.append(" dark_oak_wall_sign[facing=").append(facing.asString()).append("]");
        sb.append("{front_text:{messages:[");
        for (int i = 0; i < 4; i++) {
            sb.append("'{\"text\":\"").append(i < lines.length ? lines[i] : "").append("\"}'");
            if (i < 3) sb.append(',');
        }
        sb.append("],color:\"white\",has_glowing_text:1b}}");
        queue.add(new CmdOp(ox + lx, oz + lz, sb.toString()));
        total++;
    }

    private void spawnVillager(int lx, int lz) {
        queue.add(new SpawnOp(ox + lx + 0.5, oy, oz + lz + 0.5));
        total++;
    }

    private static BlockState bs(Block b) {
        return b.getDefaultState();
    }

    private double[] pos(int lx, int lz) {
        return new double[]{ox + lx + 0.5, oy, oz + lz + 0.5};
    }

    // ---------- рамка здания ----------

    /**
     * Система координат здания: u вдоль фасада, v вглубь (v = 0 это фасад, v = -1 это улица),
     * y вверх. facing это сторона света, в которую смотрит фасад.
     */
    private final class Frame {
        final int x0, z0, w, d;
        final Direction facing;

        Frame(int x0, int z0, int w, int d, Direction facing) {
            this.x0 = x0;
            this.z0 = z0;
            this.w = w;
            this.d = d;
            this.facing = facing;
        }

        int wx(int u, int v) {
            switch (facing) {
                case NORTH:
                    return x0 + u;
                case SOUTH:
                    return x0 + (w - 1 - u);
                case WEST:
                    return x0 + v;
                default:
                    return x0 + (d - 1 - v);
            }
        }

        int wz(int u, int v) {
            switch (facing) {
                case NORTH:
                    return z0 + v;
                case SOUTH:
                    return z0 + (d - 1 - v);
                case WEST:
                    return z0 + (w - 1 - u);
                default:
                    return z0 + u;
            }
        }

        void fill(int u1, int v1, int y1, int u2, int v2, int y2, BlockState s) {
            int ax = wx(u1, v1), bx = wx(u2, v2);
            int az = wz(u1, v1), bz = wz(u2, v2);
            CityBuilder.this.fill(Math.min(ax, bx), y1, Math.min(az, bz),
                    Math.max(ax, bx), y2, Math.max(az, bz), s);
        }

        void set(int u, int v, int y, BlockState s) {
            CityBuilder.this.set(wx(u, v), y, wz(u, v), s);
        }

        void sign(int u, int v, int y, String... lines) {
            CityBuilder.this.sign(wx(u, v), y, wz(u, v), facing, lines);
        }
    }

    // ---------- элементы города ----------

    private void lamp(int x, int z) {
        fill(x, 0, z, x, 3, z, bs(Blocks.DARK_OAK_FENCE));
        set(x, 4, z, bs(Blocks.LANTERN));
    }

    private void tree(int x, int z) {
        BlockState leaves = Blocks.OAK_LEAVES.getDefaultState().with(LeavesBlock.PERSISTENT, true);
        fill(x - 2, 3, z - 2, x + 2, 4, z + 2, leaves);
        fill(x - 1, 5, z - 1, x + 1, 5, z + 1, leaves);
        fill(x, 0, z, x, 4, z, bs(Blocks.OAK_LOG));
    }

    /** Жилая башня: стены, окна, балконы, вход, крыша. */
    private void tower(Frame f, int floors, BlockState wall, BlockState trim, BlockState roof,
                       BlockState pane, boolean balconies) {
        int w = f.w, d = f.d, h = floors * 3;

        f.fill(0, 0, 0, w - 1, 0, h - 1, wall);
        f.fill(0, d - 1, 0, w - 1, d - 1, h - 1, wall);
        f.fill(0, 0, 0, 0, d - 1, h - 1, wall);
        f.fill(w - 1, 0, 0, w - 1, d - 1, h - 1, wall);
        f.fill(0, 0, h, w - 1, d - 1, h, roof);

        // парапет на крыше
        f.fill(0, 0, h + 1, w - 1, 0, h + 1, trim);
        f.fill(0, d - 1, h + 1, w - 1, d - 1, h + 1, trim);
        f.fill(0, 0, h + 1, 0, d - 1, h + 1, trim);
        f.fill(w - 1, 0, h + 1, w - 1, d - 1, h + 1, trim);

        // межэтажные пояса на фасаде
        for (int fl = 1; fl < floors; fl++) {
            f.fill(0, 0, fl * 3, w - 1, 0, fl * 3, trim);
        }

        BlockState slab = bs(Blocks.SMOOTH_STONE_SLAB);
        BlockState rail = bs(Blocks.LIGHT_GRAY_STAINED_GLASS_PANE);

        for (int fl = 1; fl < floors; fl++) {
            int yb = fl * 3;
            for (int u = 1; u < w - 1; u++) {
                int m = u % 4;
                if (m == 1 || m == 2) {
                    f.set(u, 0, yb + 1, pane);
                    f.set(u, 0, yb + 2, pane);
                    if (balconies) {
                        f.set(u, -1, yb, slab);
                        f.set(u, -1, yb + 1, rail);
                    }
                }
                if (m == 2) {
                    f.set(u, d - 1, yb + 1, pane);
                    f.set(u, d - 1, yb + 2, pane);
                }
            }
            for (int v = 2; v < d - 2; v += 4) {
                f.set(0, v, yb + 1, pane);
                f.set(w - 1, v, yb + 1, pane);
            }
        }

        // вход в центре и козырёк
        int c = w / 2;
        f.fill(c - 1, 0, 0, c + 1, 0, 2, bs(Blocks.AIR));
        f.fill(c - 2, -1, 3, c + 2, -1, 3, trim);
        // сплошная стена под вывеской над входом (там не должно быть окна)
        f.set(c, 0, 4, wall);
    }

    // ---------- план города ----------

    private void plan() {
        BlockState air = bs(Blocks.AIR);
        BlockState white = bs(Blocks.WHITE_CONCRETE);
        BlockState asphalt = bs(Blocks.BLACK_CONCRETE);

        // 1. Расчистка, основание и плитка
        fill(-R, 0, -R, R - 1, CLEAR_H, R - 1, air);
        fill(-R, -6, -R, R - 1, -2, R - 1, bs(Blocks.STONE));
        fill(-R, -1, -R, R - 1, -1, R - 1, bs(Blocks.POLISHED_ANDESITE));
        for (int i = -R; i < R; i += 4) {
            fill(i, -1, -R, i, -1, R - 1, bs(Blocks.SMOOTH_STONE));
            fill(-R, -1, i, R - 1, -1, i, bs(Blocks.SMOOTH_STONE));
        }

        // 2. Газоны по краям
        BlockState grass = bs(Blocks.GRASS_BLOCK);
        fill(-R, -1, -R, R - 1, -1, -51, grass);
        fill(-R, -1, 51, R - 1, -1, R - 1, grass);
        fill(-R, -1, -R, -52, -1, R - 1, grass);
        fill(52, -1, -R, R - 1, -1, R - 1, grass);

        // 3. Кольцевая дорога вокруг площади
        fill(-24, -1, -24, 24, -1, -18, asphalt);
        fill(-24, -1, 18, 24, -1, 24, asphalt);
        fill(-24, -1, -24, -18, -1, 24, asphalt);
        fill(18, -1, -24, 24, -1, 24, asphalt);
        for (int i = -22; i <= 22; i += 4) {
            fill(i, -1, -21, i + 1, -1, -21, white);
            fill(i, -1, 21, i + 1, -1, 21, white);
            fill(-21, -1, i, -21, -1, i + 1, white);
            fill(21, -1, i, 21, -1, i + 1, white);
        }
        for (int i = -8; i <= 8; i += 2) {
            fill(i, -1, -23, i, -1, -19, white);
            fill(i, -1, 19, i, -1, 23, white);
            fill(-23, -1, i, -19, -1, i, white);
            fill(19, -1, i, 23, -1, i, white);
        }

        // 4. Площадь: стела с названием города
        fill(-5, 0, -5, 5, 0, 5, bs(Blocks.STONE_BRICKS));
        fill(-3, 1, 0, 3, 5, 0, bs(Blocks.LIGHT_GRAY_CONCRETE));
        fill(-3, 6, 0, 3, 6, 0, bs(Blocks.STONE_BRICKS));
        set(0, 7, 0, bs(Blocks.SEA_LANTERN));
        sign(0, 4, 1, Direction.SOUTH, "ИПОТЕЧНИНСК", "добро пожаловать");
        sign(0, 4, -1, Direction.NORTH, "ИПОТЕЧНИНСК", "добро пожаловать");

        // 5. Фонари
        for (int k = -16; k <= 16; k += 8) {
            lamp(k, -16);
            lamp(k, 16);
            lamp(-16, k);
            lamp(16, k);
        }
        for (int k = -52; k <= 52; k += 8) {
            lamp(k, -26);
            lamp(k, 26);
            lamp(-26, k);
            lamp(26, k);
        }

        // 6. Деревья
        for (int k = -52; k <= 52; k += 7) {
            tree(k, -53);
            tree(k, 53);
            tree(-54, k);
            tree(54, k);
        }
        tree(-12, -12);
        tree(12, -12);
        tree(-12, 12);
        tree(12, 12);
        tree(-28, -29);
        tree(-2, -31);
        tree(27, -30);

        // 7. Жилые дома севера (фасады на юг)
        Frame panel = new Frame(-54, -42, 25, 12, Direction.SOUTH);
        tower(panel, 10, bs(Blocks.LIGHT_GRAY_CONCRETE), bs(Blocks.WHITE_CONCRETE),
                bs(Blocks.GRAY_CONCRETE), bs(Blocks.GLASS_PANE), true);
        panel.sign(panel.w / 2, -1, 4, "Серый квартал", "панельный дом");

        Frame ant = new Frame(-26, -46, 23, 14, Direction.SOUTH);
        tower(ant, 16, bs(Blocks.ORANGE_CONCRETE), bs(Blocks.WHITE_CONCRETE),
                bs(Blocks.GRAY_CONCRETE), bs(Blocks.LIGHT_BLUE_STAINED_GLASS_PANE), true);
        ant.sign(ant.w / 2, -1, 4, "Муравейник", "комфорт-класс");

        Frame elite = new Frame(0, -44, 25, 12, Direction.SOUTH);
        tower(elite, 14, bs(Blocks.QUARTZ_BLOCK), bs(Blocks.LIGHT_GRAY_CONCRETE),
                bs(Blocks.WHITE_CONCRETE), bs(Blocks.CYAN_STAINED_GLASS_PANE), true);
        elite.sign(elite.w / 2, -1, 4, "Бельведер", "элитный ЖК");

        Frame hr1 = new Frame(30, -40, 12, 9, Direction.SOUTH);
        tower(hr1, 5, bs(Blocks.BRICKS), bs(Blocks.WHITE_CONCRETE),
                bs(Blocks.GRAY_CONCRETE), bs(Blocks.GLASS_PANE), false);
        hr1.sign(hr1.w / 2, -1, 4, "Хрущёвка", "дом 1");

        Frame hr2 = new Frame(44, -40, 11, 9, Direction.SOUTH);
        tower(hr2, 5, bs(Blocks.BRICKS), bs(Blocks.WHITE_CONCRETE),
                bs(Blocks.GRAY_CONCRETE), bs(Blocks.GLASS_PANE), false);
        hr2.sign(hr2.w / 2, -1, 4, "Хрущёвка", "дом 2");

        // 8. ДолгоБанк (восток, фасад на запад)
        Frame bank = new Frame(30, -12, 24, 14, Direction.WEST);
        tower(bank, 4, bs(Blocks.BLUE_CONCRETE), bs(Blocks.WHITE_CONCRETE),
                bs(Blocks.GRAY_CONCRETE), bs(Blocks.CYAN_STAINED_GLASS_PANE), false);
        bank.sign(bank.w / 2, -1, 4, "ДолгоБанк", "ипотека и займы");

        // 9. Ломбард (запад, фасад на восток)
        Frame pawn = new Frame(-44, -14, 12, 12, Direction.EAST);
        box(pawn, 5, bs(Blocks.DEEPSLATE_BRICKS), bs(Blocks.DEEPSLATE_TILES));
        pawn.fill(0, 0, 3, pawn.w - 1, 0, 4, bs(Blocks.YELLOW_CONCRETE));
        pawn.fill(2, 0, 1, pawn.w - 3, 0, 2, bs(Blocks.GLASS));
        pawn.fill(pawn.w / 2 - 1, 0, 0, pawn.w / 2 + 1, 0, 2, air);
        pawn.sign(pawn.w / 2, -1, 3, "ЛОМБАРД", "займ 24/7");
        roofLights(pawn, 5);

        // 10. Магазин «Пятёрочка» (юг, фасад на север)
        Frame shop = new Frame(-30, 30, 20, 11, Direction.NORTH);
        box(shop, 5, white, white);
        shop.fill(0, 0, 3, shop.w - 1, 0, 3, bs(Blocks.RED_CONCRETE));
        shop.fill(0, 0, 4, shop.w - 1, 0, 4, bs(Blocks.LIME_CONCRETE));
        shop.fill(1, 0, 0, shop.w - 2, 0, 2, bs(Blocks.GLASS));
        shop.fill(shop.w / 2 - 1, 0, 0, shop.w / 2 + 1, 0, 2, air);
        shop.sign(shop.w / 2, -1, 3, "Пятёрочка", "у дома");
        roofLights(shop, 5);

        // 11. Казино «Весёлая обезьянка»
        Frame casino = new Frame(-8, 30, 18, 12, Direction.NORTH);
        tower(casino, 3, bs(Blocks.PURPLE_CONCRETE), bs(Blocks.YELLOW_CONCRETE),
                bs(Blocks.GRAY_CONCRETE), bs(Blocks.MAGENTA_STAINED_GLASS_PANE), false);
        casino.fill(1, -1, 0, 1, -1, 3, bs(Blocks.GOLD_BLOCK));
        casino.fill(casino.w - 2, -1, 0, casino.w - 2, -1, 3, bs(Blocks.GOLD_BLOCK));
        casino.sign(casino.w / 2, -1, 4, "КАЗИНО", "Весёлая обезьянка");

        // 12. СИЗО
        Frame jail = new Frame(12, 30, 15, 11, Direction.NORTH);
        box(jail, 6, bs(Blocks.STONE_BRICKS), bs(Blocks.STONE_BRICKS));
        for (int u = 2; u < jail.w - 2; u += 3) {
            jail.set(u, 0, 3, bs(Blocks.IRON_BARS));
        }
        jail.fill(jail.w / 2 - 1, 0, 0, jail.w / 2 + 1, 0, 2, air);
        jail.fill(5, 3, 0, 9, 7, 3, bs(Blocks.IRON_BARS));
        jail.fill(6, 4, 0, 8, 6, 3, air);
        jail.sign(jail.w / 2, -1, 3, "СИЗО", "следственный изолятор");
        roofLights(jail, 6);

        // 13. Рублёвка: участок с забором, особняком и бассейном
        fill(29, -1, 28, 52, -1, 50, grass);
        fill(38, -1, 28, 41, -1, 31, bs(Blocks.SMOOTH_STONE));
        fill(29, 0, 28, 52, 1, 28, bs(Blocks.IRON_BARS));
        fill(29, 0, 50, 52, 1, 50, bs(Blocks.IRON_BARS));
        fill(29, 0, 28, 29, 1, 50, bs(Blocks.IRON_BARS));
        fill(52, 0, 28, 52, 1, 50, bs(Blocks.IRON_BARS));
        fill(38, 0, 28, 41, 1, 28, air);

        Frame villa = new Frame(31, 32, 16, 12, Direction.NORTH);
        box(villa, 7, bs(Blocks.QUARTZ_BLOCK), bs(Blocks.QUARTZ_SLAB));
        villa.fill(1, 0, 1, villa.w - 2, 0, 2, bs(Blocks.GLASS));
        villa.fill(1, 0, 4, villa.w - 2, 0, 5, bs(Blocks.GLASS));
        villa.fill(villa.w / 2 - 1, 0, 0, villa.w / 2 + 1, 0, 2, air);
        villa.fill(0, 0, 3, villa.w - 1, 0, 3, bs(Blocks.LIGHT_GRAY_CONCRETE));
        villa.sign(villa.w / 2, -1, 3, "Рублёвка", "частный дом");
        roofLights(villa, 7);

        fill(34, -4, 45, 46, -1, 49, bs(Blocks.WATER));
        tree(31, 47);
        tree(50, 47);

        // 14. Жители
        for (int i = 0; i < 24; i++) {
            int x, z;
            do {
                x = rng.nextInt(31) - 15;
                z = rng.nextInt(31) - 15;
            } while (Math.abs(x) <= 4 && Math.abs(z) <= 4);
            spawnVillager(x, z);
        }

        // 15. Точки для такси и СИЗО
        st.pois.put("plaza", pos(0, 8));
        st.pois.put("bank", pos(27, 0));
        st.pois.put("casino", pos(1, 28));
        st.pois.put("pawn", pos(-31, -8));
        st.pois.put("shop", pos(-20, 28));
        st.pois.put("home_hrush", pos(36, -30));
        st.pois.put("home_panelka", pos(-42, -29));
        st.pois.put("home_novostroyka", pos(-15, -31));
        st.pois.put("home_elite", pos(12, -31));
        st.pois.put("home_rublevka", pos(40, 27));

        int jlx = jail.wx(7, 5);
        int jlz = jail.wz(7, 5);
        st.hasJail = true;
        st.jx = ox + jlx + 0.5;
        st.jy = oy;
        st.jz = oz + jlz + 0.5;
        st.markDirty();
    }

    /** Простая коробка: четыре стены высотой h и плоская крыша. */
    private void box(Frame f, int h, BlockState wall, BlockState roof) {
        int w = f.w, d = f.d;
        f.fill(0, 0, 0, w - 1, 0, h - 1, wall);
        f.fill(0, d - 1, 0, w - 1, d - 1, h - 1, wall);
        f.fill(0, 0, 0, 0, d - 1, h - 1, wall);
        f.fill(w - 1, 0, 0, w - 1, d - 1, h - 1, wall);
        f.fill(0, 0, h, w - 1, d - 1, h, roof);
    }

    /** Светильники в потолке, чтобы внутри было светло. */
    private void roofLights(Frame f, int roofY) {
        for (int u = 3; u < f.w - 2; u += 4) {
            for (int v = 3; v < f.d - 2; v += 4) {
                f.set(u, v, roofY, bs(Blocks.SEA_LANTERN));
            }
        }
    }
}
