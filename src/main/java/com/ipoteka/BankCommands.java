package com.ipoteka;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.command.CommandSource;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.ipoteka.IpotekaMod.rub;

public final class BankCommands {
    private static final Random RNG = new Random();

    private static final String[] SYMBOLS = {"Банан", "Вишня", "Семёрка", "Обезьяна"};
    private static final int[] TRIPLE_MULT = {5, 8, 15, 30};
    private static final String[] CHICKENS = {"Бройлер", "Несушка", "Петя", "Табака", "Рябушка"};

    private BankCommands() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> d,
                                CommandRegistryAccess reg,
                                CommandManager.RegistrationEnvironment env) {
        d.register(CommandManager.literal("bank")
                .then(CommandManager.literal("balance").executes(c -> balance(c.getSource())))
                .then(CommandManager.literal("work").executes(c -> work(c.getSource())))
                .then(CommandManager.literal("steal").executes(c -> steal(c.getSource())))
                .then(CommandManager.literal("pawn").executes(c -> pawn(c.getSource())))
                .then(CommandManager.literal("bail").executes(c -> bail(c.getSource())))
                .then(CommandManager.literal("phone").executes(c -> phone(c.getSource())))
                .then(CommandManager.literal("setjail")
                        .requires(s -> s.hasPermissionLevel(2))
                        .executes(c -> setJail(c.getSource())))
                .then(CommandManager.literal("buildcity")
                        .requires(s -> s.hasPermissionLevel(2))
                        .executes(c -> buildCity(c.getSource())))
                .then(CommandManager.literal("taxi")
                        .then(CommandManager.argument("place", StringArgumentType.word())
                                .suggests((ctx, b) -> CommandSource.suggestMatching(taxiPlaces(ctx.getSource()), b))
                                .executes(c -> taxi(c.getSource(), StringArgumentType.getString(c, "place")))))
                .then(CommandManager.literal("slots")
                        .then(CommandManager.argument("amount", LongArgumentType.longArg(100))
                                .executes(c -> slots(c.getSource(), LongArgumentType.getLong(c, "amount")))))
                .then(CommandManager.literal("bet")
                        .then(CommandManager.argument("chicken", IntegerArgumentType.integer(1, 5))
                                .then(CommandManager.argument("amount", LongArgumentType.longArg(100))
                                        .executes(c -> bet(c.getSource(),
                                                IntegerArgumentType.getInteger(c, "chicken"),
                                                LongArgumentType.getLong(c, "amount"))))))
                .then(CommandManager.literal("loan")
                        .then(CommandManager.literal("take")
                                .then(CommandManager.argument("amount", LongArgumentType.longArg(1000, IpotekaMod.MAX_LOAN))
                                        .executes(c -> loanTake(c.getSource(), LongArgumentType.getLong(c, "amount")))))
                        .then(CommandManager.literal("repay").executes(c -> loanRepay(c.getSource()))))
                .then(CommandManager.literal("mortgage")
                        .then(CommandManager.literal("list").executes(c -> mortgageList(c.getSource())))
                        .then(CommandManager.literal("take")
                                .then(CommandManager.argument("id", StringArgumentType.word())
                                        .suggests((ctx, b) -> CommandSource.suggestMatching(Property.ids(), b))
                                        .executes(c -> mortgageTake(c.getSource(), StringArgumentType.getString(c, "id")))))
                        .then(CommandManager.literal("sell").executes(c -> mortgageSell(c.getSource())))));
    }

    // ---------- вспомогательное ----------

    private static int ok(ServerCommandSource s, String text) {
        s.sendFeedback(() -> Text.literal(text).formatted(Formatting.GREEN), false);
        return 1;
    }

    private static int info(ServerCommandSource s, String text) {
        s.sendFeedback(() -> Text.literal(text).formatted(Formatting.YELLOW), false);
        return 1;
    }

    private static int err(ServerCommandSource s, String text) {
        s.sendError(Text.literal(text));
        return 0;
    }

    private static boolean jailed(ServerCommandSource s, Account a) {
        if (a.jailLeft > 0) {
            err(s, "Ты в СИЗО, осталось " + a.jailLeft + " с. Выйти раньше: адвокат, 20 000 ₽.");
            return true;
        }
        return false;
    }

    private static List<String> taxiPlaces(ServerCommandSource s) {
        List<String> l = new ArrayList<>();
        l.add("home");
        for (String k : BankState.get(s.getServer()).pois.keySet()) {
            if (!k.startsWith("home_")) l.add(k);
        }
        return l;
    }

    // ---------- команды ----------

    private static int balance(ServerCommandSource s) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        Account a = BankState.get(s.getServer()).acc(p.getUuid());
        Property prop = Property.byId(a.property);

        StringBuilder sb = new StringBuilder();
        sb.append("Баланс: ").append(rub(a.balance)).append('\n');
        if (prop != null) {
            sb.append("Жильё: ").append(prop.title).append(", ").append(a.homeText());
            if (a.mortgageMonths > 0) {
                sb.append(" (ипотека: долг ").append(rub(a.mortgageLeft))
                        .append(", платёж ").append(rub(a.mortgagePayment))
                        .append(", платежей: ").append(a.mortgageMonths).append(')');
            } else {
                sb.append(" (выкуплено)");
            }
            sb.append('\n');
        } else {
            sb.append("Жильё: нет (ночуешь где придётся)\n");
        }
        if (a.loanLeft > 0) sb.append("Микрозайм: ").append(rub(a.loanLeft)).append('\n');
        if (a.loot > 0) sb.append("Краденое: ").append(rub(a.loot)).append('\n');
        if (a.heat > 0) sb.append("Розыск: ").append(a.heat).append('\n');
        sb.append("Платёж в конце дня: ").append(rub(a.dueToday()));
        return info(s, sb.toString());
    }

    private static int phone(ServerCommandSource s) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        p.getInventory().offerOrDrop(new ItemStack(IpotekaMod.PHONE.get()));
        return ok(s, "Держи новый смартфон. ПКМ открывает меню.");
    }

    private static int work(ServerCommandSource s) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        Account a = BankState.get(s.getServer()).acc(p.getUuid());
        if (jailed(s, a)) return 0;
        if (a.workCd > 0) return err(s, "Смена в «Пятёрочке» начнётся через " + a.workCd + " с.");
        long pay = 4_000 + RNG.nextInt(2_001);
        a.balance += pay;
        a.workCd = 120;
        return ok(s, "Отработал смену в «Пятёрочке»: +" + rub(pay));
    }

    private static int steal(ServerCommandSource s) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        BankState st = BankState.get(s.getServer());
        Account a = st.acc(p.getUuid());
        if (jailed(s, a)) return 0;
        if (a.stealCd > 0) return err(s, "Подожди " + a.stealCd + " с, не светись.");

        List<VillagerEntity> near = p.getServerWorld().getEntitiesByClass(
                VillagerEntity.class, p.getBoundingBox().expand(3.5), VillagerEntity::isAlive);
        if (near.isEmpty()) return err(s, "Рядом нет прохожих, у которых можно что-то стащить.");

        VillagerEntity v = near.get(0);
        a.stealCd = 15;
        if (RNG.nextInt(100) < 55) {
            long loot = 500 + RNG.nextInt(4_500);
            a.loot += loot;
            a.heat += 1;
            return ok(s, "Стащил вещи на " + rub(loot) + ". Неси в ломбард.");
        }
        a.heat += 2;
        v.playSound(SoundEvents.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
        if (RNG.nextInt(100) < 35) {
            GameLoop.arrest(s.getServer(), p, a, st, 45);
            return 0;
        }
        return err(s, "Прохожий заметил тебя и закричал. Розыск вырос.");
    }

    private static int pawn(ServerCommandSource s) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        Account a = BankState.get(s.getServer()).acc(p.getUuid());
        if (jailed(s, a)) return 0;
        if (a.loot <= 0) return err(s, "Нечего нести в ломбард.");
        long pay = a.loot * 60 / 100;
        a.balance += pay;
        a.loot = 0;
        return ok(s, "Скупщик в ломбарде дал " + rub(pay) + " и не задавал вопросов.");
    }

    private static int bail(ServerCommandSource s) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        Account a = BankState.get(s.getServer()).acc(p.getUuid());
        if (a.jailLeft <= 0) return err(s, "Ты и так на свободе.");
        long cost = 20_000;
        if (a.balance < cost) return err(s, "Залог 20 000 ₽, а у тебя " + rub(a.balance) + ".");
        a.balance -= cost;
        a.jailLeft = 0;
        return ok(s, "Адвокат внёс залог. Ты свободен.");
    }

    private static int setJail(ServerCommandSource s) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        BankState st = BankState.get(s.getServer());
        st.hasJail = true;
        st.jx = p.getX();
        st.jy = p.getY();
        st.jz = p.getZ();
        st.markDirty();
        return ok(s, "Точка СИЗО установлена здесь.");
    }

    private static int buildCity(ServerCommandSource s) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        BankState st = BankState.get(s.getServer());
        String error = CityBuilder.start(p.getServerWorld(), p, st);
        if (error != null) return err(s, error);
        return ok(s, "Строю Ипотечинск вокруг тебя (112 x 112 блоков). Стой рядом, это займёт пару минут.");
    }

    private static int taxi(ServerCommandSource s, String place) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        BankState st = BankState.get(s.getServer());
        Account a = st.acc(p.getUuid());
        if (jailed(s, a)) return 0;

        String key = place;
        if (place.equals("home")) {
            if (a.property.isEmpty()) return err(s, "У тебя нет жилья.");
            key = "home_" + a.property;
        }
        double[] pos = st.pois.get(key);
        if (pos == null) return err(s, "Такого места нет. Город построен? (/bank buildcity)");
        if (a.balance < IpotekaMod.TAXI_PRICE) return err(s, "Такси стоит " + rub(IpotekaMod.TAXI_PRICE) + ".");

        a.balance -= IpotekaMod.TAXI_PRICE;
        p.teleport(s.getServer().getOverworld(), pos[0], pos[1], pos[2], p.getYaw(), p.getPitch());
        return info(s, "Такси довезло. -" + rub(IpotekaMod.TAXI_PRICE));
    }

    private static int slots(ServerCommandSource s, long amount) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        Account a = BankState.get(s.getServer()).acc(p.getUuid());
        if (jailed(s, a)) return 0;
        if (a.balance < amount) return err(s, "Не хватает денег. Баланс: " + rub(a.balance));

        a.balance -= amount;
        int x = pickSymbol(), y = pickSymbol(), z = pickSymbol();
        String line = "[ " + SYMBOLS[x] + " | " + SYMBOLS[y] + " | " + SYMBOLS[z] + " ]";

        long win = 0;
        if (x == y && y == z) win = amount * TRIPLE_MULT[x];
        else if (x == y || y == z || x == z) win = amount / 2;
        a.balance += win;

        if (win > amount) return ok(s, "Весёлая обезьянка: " + line + " Выигрыш " + rub(win) + "!");
        if (win > 0) return info(s, "Весёлая обезьянка: " + line + " Вернули половину: " + rub(win));
        return err(s, "Весёлая обезьянка: " + line + " Проигрыш " + rub(amount) + ".");
    }

    private static int pickSymbol() {
        int r = RNG.nextInt(100);
        if (r < 40) return 0;
        if (r < 70) return 1;
        if (r < 90) return 2;
        return 3;
    }

    private static int bet(ServerCommandSource s, int chicken, long amount) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        Account a = BankState.get(s.getServer()).acc(p.getUuid());
        if (jailed(s, a)) return 0;
        if (a.balance < amount) return err(s, "Не хватает денег. Баланс: " + rub(a.balance));

        a.balance -= amount;
        int winner = RNG.nextInt(5) + 1;
        String race = "Куриные бега! Победил №" + winner + " (" + CHICKENS[winner - 1] + "). Твоя ставка: №"
                + chicken + " (" + CHICKENS[chicken - 1] + ").";
        if (winner == chicken) {
            long win = amount * 4;
            a.balance += win;
            return ok(s, race + " Выигрыш " + rub(win) + "!");
        }
        return err(s, race + " Проиграл " + rub(amount) + ".");
    }

    private static int loanTake(ServerCommandSource s, long amount) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        Account a = BankState.get(s.getServer()).acc(p.getUuid());
        if (a.loanLeft > 0) return err(s, "Сначала верни прошлый займ: " + rub(a.loanLeft));
        a.balance += amount;
        a.loanLeft = amount;
        long due = Math.round(amount * (1 + IpotekaMod.LOAN_RATE));
        return info(s, "Микрозайм " + rub(amount) + " выдан. В конце дня вернуть " + rub(due)
                + " (+30%), иначе придут коллекторы.");
    }

    private static int loanRepay(ServerCommandSource s) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        Account a = BankState.get(s.getServer()).acc(p.getUuid());
        if (a.loanLeft <= 0) return err(s, "Займов нет.");
        if (a.balance < a.loanLeft) return err(s, "Не хватает: нужно " + rub(a.loanLeft));
        a.balance -= a.loanLeft;
        long paid = a.loanLeft;
        a.loanLeft = 0;
        return ok(s, "Досрочно погасил микрозайм без процентов: -" + rub(paid));
    }

    private static int mortgageList(ServerCommandSource s) {
        StringBuilder sb = new StringBuilder("Недвижимость в ипотеку (" + IpotekaMod.MORTGAGE_DAYS + " дн.):\n");
        for (Property pr : Property.values()) {
            sb.append(pr.id).append(" — ").append(pr.title)
                    .append(": цена ").append(rub(pr.price))
                    .append(", взнос ").append(rub(pr.down()))
                    .append(", платёж ").append(rub(pr.payment()))
                    .append("/день + ЖКХ ").append(rub(pr.utilities())).append('\n');
        }
        sb.append("Купить: /bank mortgage take <id>");
        return info(s, sb.toString());
    }

    private static int mortgageTake(ServerCommandSource s, String id) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        Account a = BankState.get(s.getServer()).acc(p.getUuid());
        Property pr = Property.byId(id);
        if (pr == null) return err(s, "Нет такой недвижимости.");
        if (!a.property.isEmpty()) return err(s, "У тебя уже есть жильё. Сначала продай его.");
        if (a.balance < pr.down()) return err(s, "Первый взнос " + rub(pr.down()) + ", а у тебя " + rub(a.balance) + ".");

        a.balance -= pr.down();
        a.property = pr.id;
        a.mortgageLeft = pr.price - pr.down();
        a.mortgagePayment = pr.payment();
        a.mortgageMonths = IpotekaMod.MORTGAGE_DAYS;
        if (pr.floors > 0) {
            a.floor = 1 + RNG.nextInt(pr.floors);
            a.flat = (a.floor - 1) * 4 + 1 + RNG.nextInt(4);
        } else {
            a.floor = 0;
            a.flat = 1 + RNG.nextInt(30);
        }
        return ok(s, "Ипотека оформлена: " + pr.title + ", " + a.homeText() + ". Платёж "
                + rub(pr.payment()) + " в день, коммуналка " + rub(pr.utilities()) + ".");
    }

    private static int mortgageSell(ServerCommandSource s) throws CommandSyntaxException {
        ServerPlayerEntity p = s.getPlayerOrThrow();
        Account a = BankState.get(s.getServer()).acc(p.getUuid());
        Property pr = Property.byId(a.property);
        if (pr == null) return err(s, "Продавать нечего.");
        long proceeds = pr.price * 80 / 100 - a.mortgageLeft;
        if (a.balance + proceeds < 0) return err(s, "После продажи не хватит денег погасить ипотеку.");
        a.balance += proceeds;
        a.property = "";
        a.flat = 0;
        a.floor = 0;
        a.mortgageLeft = 0;
        a.mortgagePayment = 0;
        a.mortgageMonths = 0;
        return info(s, "Продал жильё за 80% цены. После погашения ипотеки: " + rub(proceeds));
    }
}
