/*
 *    spirit-fix
 *    Copyright (C) 2025  ketikai
 *
 *    This program is free software: you can redistribute it and/or modify
 *    it under the terms of the GNU General Public License as published by
 *    the Free Software Foundation, either version 3 of the License, or
 *    (at your option) any later version.
 *
 *    This program is distributed in the hope that it will be useful,
 *    but WITHOUT ANY WARRANTY; without even the implied warranty of
 *    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *    GNU General Public License for more details.
 *
 *    You should have received a copy of the GNU General Public License
 *    along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package pers.ketikai.minecraft.spigot.spiritfix.subscriber;

import eos.moe.dragoncore.api.SlotAPI;
import eos.moe.dragoncore.api.event.PlayerSlotUpdateEvent;
import lombok.NonNull;
import me.yeezhi.soulringx.SoulRingX;
import me.yeezhi.soulringx.api.ISoulRingXAPI;
import me.yeezhi.soulringx.api.event.StoreItemAddEvent;
import me.yeezhi.soulringx.api.event.StoreItemTakeEvent;
import me.yeezhi.soulringx.core.entity.PlayerData;
import me.yeezhi.soulringx.core.entity.SoulPage;
import me.yeezhi.soulringx.core.entity.StoreItem;
import me.yeezhi.yeecore.internal.util.ItemUtil;
import me.yeezhi.yeegem.YeeGem;
import me.yeezhi.yeegem.api.IYeeGemAPI;
import me.yeezhi.yeegem.internal.entity.GemSlot;
import me.yeezhi.yeegem.internal.entity.GemTag;
import net.minecraft.server.v1_12_R1.NBTBase;
import net.minecraft.server.v1_12_R1.NBTTagCompound;
import net.minecraft.server.v1_12_R1.NBTTagList;
import net.minecraft.server.v1_12_R1.NBTTagLong;
import net.minecraft.server.v1_12_R1.NBTTagString;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.craftbukkit.v1_12_R1.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import pers.ketikai.minecraft.spigot.spiritfix.Module;
import pers.ketikai.minecraft.spigot.spiritfix.configuration.SpiritFixConfiguration;
import pers.ketikai.minecraft.spigot.spiritfix.exception.SpiritFixException;
import pers.ketikai.minecraft.spigot.spiritfix.slot.AbstractSlot;
import pers.ketikai.minecraft.spigot.spiritfix.slot.DragonSlot;
import pers.ketikai.minecraft.spigot.spiritfix.slot.MinecraftSlot;
import pers.ketikai.minecraft.spigot.spiritfix.slot.Slot;
import pers.neige.neigeitems.event.ItemDropEvent;
import pers.neige.neigeitems.event.ItemGiveEvent;
import pers.neige.neigeitems.event.ItemPackDropEvent;
import pers.neige.neigeitems.event.ItemPackGiveEvent;
import team.idealstate.sugar.logging.Log;
import team.idealstate.sugar.next.boot.jackson.codec.json.JacksonJsonCodec;
import team.idealstate.sugar.next.calculate.Expression;
import team.idealstate.sugar.next.context.ContextHolder;
import team.idealstate.sugar.next.context.annotation.component.Subscriber;
import team.idealstate.sugar.next.context.annotation.feature.Autowired;
import team.idealstate.sugar.next.context.aware.ContextHolderAware;
import team.idealstate.sugar.next.context.lifecycle.Destroyable;
import team.idealstate.sugar.next.context.lifecycle.Initializable;
import team.idealstate.sugar.next.databind.codec.Codec;
import team.idealstate.sugar.next.stacktrace.StackTraceUtils;
import team.idealstate.sugar.string.StringUtils;
import team.idealstate.sugar.validate.annotation.NotNull;
import team.idealstate.sugar.validate.annotation.Nullable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Subscriber
public class SpiritFixSubscriber implements Listener, ContextHolderAware, Initializable, Destroyable, SpiritFixConfiguration.Holder {

    private final AtomicReference<SpiritFixConfiguration> configuration = new AtomicReference<>(null);
    private final Map<String, Slot> slots = new HashMap<>(64);
    private final ThreadLocal<Boolean> flag = ThreadLocal.withInitial(() -> false);
    private volatile Codec codec;

    @Autowired
    public void setCodec(@NotNull JacksonJsonCodec codec) {
        this.codec = codec;
    }

    @Override
    @Autowired
    public void setConfiguration(@NotNull SpiritFixConfiguration configuration) {
        this.configuration.set(configuration);
    }

    private volatile Plugin plugin;

    @Override
    public void setContextHolder(@NotNull ContextHolder contextHolder) {
        this.plugin = (Plugin) contextHolder;
    }

    private final Set<UUID> joined = new ConcurrentSkipListSet<>();
    private Integer taskId = null;

    @Override
    public void initialize() {
        this.taskId = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID uuid : joined) {
                if (!joined.remove(uuid)) {
                    continue;
                }
                try {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player == null) {
                        continue;
                    }
                    ISoulRingXAPI soulRingXAPI = SoulRingX.INSTANCE.getSoulRingXAPI();
                    PlayerData data = soulRingXAPI.getPlayerData(player);
                    Map<String, SoulPage> pages = data.getSoulPages();
                    boolean changed = false;
                    for (Map.Entry<String, SoulPage> entry : pages.entrySet()) {
                        for (StoreItem storeItem : entry.getValue().getStoreItems()) {
                            if (applyFixers(null, player, new SoulRingXListener.StoreItemSlot(storeItem), storeItem.getItemStack())) {
                                changed = true;
                            }
                        }
                    }
                    if (changed) {
                        soulRingXAPI.setPlayerData(player, data);
                    }
                    PlayerInventory inventory = player.getInventory();
                    if (inventory != null) {
                        for (int i = 0; i < inventory.getSize(); i++) {
                            applyFixers(null, player, new MinecraftPlayerInventorySlot(inventory, i), inventory.getItem(i));
                        }
                    }
                    Map<String, ItemStack> map = SlotAPI.getCacheAllSlotItem(player);
                    for (Map.Entry<String, ItemStack> entry : map.entrySet()) {
                        applyFixers(null, player, dragonSlot(entry.getKey()), entry.getValue());
                    }
                } catch (RuntimeException e) {
                    joined.add(uuid);
                }
            }
        }, 1L, 1L).getTaskId();
    }

    @Override
    public void destroy() {
        if (taskId != null) {
            Bukkit.getScheduler().cancelTask(taskId);
            this.taskId = null;
        }
        slots.clear();
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void on(PlayerJoinEvent event) {
        joined.add(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void on(PlayerQuitEvent event) {
        joined.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(PluginEnableEvent event) {
        if ("SoulRingX".equalsIgnoreCase(event.getPlugin().getName())) {
            Bukkit.getPluginManager().registerEvents(new SoulRingXListener(this), plugin);
        }
    }

    public static final class SoulRingXListener implements Listener {

        private final SpiritFixSubscriber subscriber;

        public SoulRingXListener(@NotNull SpiritFixSubscriber subscriber) {
            this.subscriber = subscriber;
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void on(StoreItemAddEvent event) {
            Player player = Bukkit.getPlayerExact(event.getOwner());
            if (player == null) {
                return;
            }
            Slot slot = new StoreItemAddSlot(event);
            subscriber.applyFixers(event.getClass(), player, slot, event.getItemStack());
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void on(StoreItemTakeEvent event) {
            Player player = Bukkit.getPlayerExact(event.getOwner());
            if (player == null) {
                return;
            }
            Slot slot = new StoreItemTakeSlot(event);
            subscriber.applyFixers(event.getClass(), player, slot, event.getItemStack());
        }



        private static final class StoreItemSlot extends AbstractSlot {

            public static final String NAMESPACE = "store";
            public static final String CODE = "item";
            private final StoreItem storeItem;

            public StoreItemSlot(@NotNull StoreItem storeItem) {
                super(NAMESPACE, CODE);
                this.storeItem = storeItem;
            }

            @Override
            public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
                storeItem.setItemStack(itemStack);
            }

            @NotNull
            @Override
            public ItemStack getItemStack(@NotNull Player player) {
                return storeItem.getItemStack();
            }
        }

        private static final Field ITEM_STACK_HANDLE_FIELD;

        static {
            try {
                ITEM_STACK_HANDLE_FIELD = CraftItemStack.class.getDeclaredField("handle");
                ITEM_STACK_HANDLE_FIELD.setAccessible(true);
            } catch (NoSuchFieldException e) {
                throw new RuntimeException(e);
            }
        }

        private static final class StoreItemAddSlot extends AbstractSlot {

            public static final String NAMESPACE = "store";
            public static final String CODE = "item_add";
            private final StoreItemAddEvent event;

            public StoreItemAddSlot(@NotNull StoreItemAddEvent event) {
                super(NAMESPACE, CODE);
                this.event = event;
            }

            @Override
            public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
                net.minecraft.server.v1_12_R1.ItemStack handle;
                try {
                    handle = (net.minecraft.server.v1_12_R1.ItemStack) ITEM_STACK_HANDLE_FIELD.get(event.getItemStack());
                } catch (IllegalAccessException e) {
                    throw new RuntimeException(e);
                }
                handle.setTag(CraftItemStack.asNMSCopy(itemStack).getTag());
            }

            @NotNull
            @Override
            public ItemStack getItemStack(@NotNull Player player) {
                return event.getItemStack();
            }
        }

        private static final class StoreItemTakeSlot extends AbstractSlot {

            public static final String NAMESPACE = "store";
            public static final String CODE = "item_take";
            private final StoreItemTakeEvent event;

            public StoreItemTakeSlot(@NotNull StoreItemTakeEvent event) {
                super(NAMESPACE, CODE);
                this.event = event;
            }

            @Override
            public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
                net.minecraft.server.v1_12_R1.ItemStack handle;
                try {
                    handle = (net.minecraft.server.v1_12_R1.ItemStack) ITEM_STACK_HANDLE_FIELD.get(event.getItemStack());
                } catch (IllegalAccessException e) {
                    throw new RuntimeException(e);
                }
                handle.setTag(CraftItemStack.asNMSCopy(itemStack).getTag());
            }

            @NotNull
            @Override
            public ItemStack getItemStack(@NotNull Player player) {
                return event.getItemStack();
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(ItemGiveEvent event) {
        Player player = event.getPlayer();
        Slot slot = new NeigeItemGiveSlot(event);
        applyFixers(event.getClass(), player, slot, slot.getItemStack(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(ItemPackGiveEvent event) {
        Player player = event.getPlayer();
        int size = event.getItemStacks().size();
        for (int i = 0; i < size; i++) {
            Slot slot = new NeigeItemPackGiveSlot(event, i);
            applyFixers(event.getClass(), player, slot, slot.getItemStack(player));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(ItemDropEvent event) {
        OfflinePlayer parser = event.getParser();
        if (parser == null) {
            return;
        }
        Player player = parser.getPlayer();
        if (player == null) {
            return;
        }
        Slot slot = new NeigeItemDropSlot(event);
        applyFixers(event.getClass(), player, slot, slot.getItemStack(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(ItemPackDropEvent event) {
        OfflinePlayer parser = event.getParser();
        if (parser == null) {
            return;
        }
        Player player = parser.getPlayer();
        if (player == null) {
            return;
        }
        int size = event.getItemStacks().size();
        for (int i = 0; i < size; i++) {
            Slot slot = new NeigeItemPackDropSlot(event, i);
            applyFixers(event.getClass(), player, slot, slot.getItemStack(player));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(InventoryClickEvent event) {
        Inventory clickedInventory = event.getClickedInventory();
        if (clickedInventory == null) {
            return;
        }
        InventoryHolder holder = clickedInventory.getHolder();
        if (!(holder instanceof Player)) {
            return;
        }
        Player player = (Player) holder;
        Slot slot = new MinecraftInventoryClickSlot(event);
        applyFixers(event.getClass(), player, slot, slot.getItemStack(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(InventoryCreativeEvent event) {
        on((InventoryClickEvent) event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        Slot slot = new MinecraftSwapHandSlot(event);
        applyFixers(event.getClass(), player, slot, slot.getItemStack(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        Slot slot = minecraftSlot(event.getNewSlot());
        applyFixers(event.getClass(), player, slot, slot.getItemStack(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        Slot slot = new MinecraftPickupSlot(event);
        applyFixers(event.getClass(), player, slot, slot.getItemStack(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        Slot slot = new MinecraftDropSlot(event);
        applyFixers(event.getClass(), player, slot, slot.getItemStack(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void on(PlayerSlotUpdateEvent event) {
        String identifier = event.getIdentifier();
        if (identifier == null) {
            return;
        }
        applyFixers(event.getClass(), event.getPlayer(), dragonSlot(identifier), event.getItemStack());
    }

    @NotNull
    private Slot minecraftSlot(int index) {
        return slots.computeIfAbsent(
                MinecraftSlot.NAMESPACE + Slot.SEPARATOR + index,
                k -> new MinecraftSlot(MinecraftSlot.NAMESPACE, String.valueOf(index)));
    }

    @NotNull
    private Slot dragonSlot(@NotNull String identifier) {
        return slots.computeIfAbsent(
                DragonSlot.NAMESPACE + Slot.SEPARATOR + identifier,
                k -> new DragonSlot(DragonSlot.NAMESPACE, identifier));
    }

    private static final String ID = Module.ARTIFACT_ID.replace('-', '_');

    @SuppressWarnings("unchecked")
    private ItemStack fix(@NotNull List<SpiritFixConfiguration.Fixer> fixers, @NotNull Map<String, Number> context, @NotNull Player player, @NotNull ItemStack itemStack) {
        net.minecraft.server.v1_12_R1.ItemStack nms = CraftItemStack.asNMSCopy(itemStack);
        NBTTagCompound tag = nms.getTag();
        if (tag == null) {
            return null;
        }
        NBTTagList list = tag.getList(ID, new NBTTagLong(0L).getTypeId());
        Set<Long> applies = new LinkedHashSet<>(fixers.size());
        F: for (SpiritFixConfiguration.Fixer fixer : fixers) {
            long id = fixer.getId();
            for (int i = 0; i < list.size(); i++) {
                if (id == ((NBTTagLong) list.i(i)).d()) {
                    continue F;
                }
            }
            applies.add(id);
        }
        if (applies.isEmpty()) {
            return null;
        }
        List<String> lore = null;
        ItemMeta itemMeta = null;
        if (itemStack.hasItemMeta()) {
            itemMeta = itemStack.getItemMeta();
            if (itemMeta.hasLore()) {
                List<String> temp = itemMeta.getLore();
                if (!temp.isEmpty()) {
                    lore = new ArrayList<>(temp);
                }
            }
        }
        NBTTagCompound neigeItems = tag.getCompound("NeigeItems");
        String temp;
        temp = neigeItems.getString("id");
        String neigeId = null;
        if (StringUtils.isNotBlank(temp)) {
            neigeId = temp;
        }
        temp = neigeItems.getString("data");
        Map<String, String> data = null;
        if (StringUtils.isNotBlank(temp)) {
            data = codec.deserialize(temp.getBytes(), Map.class);
        }
        for (SpiritFixConfiguration.Fixer fixer : fixers) {
            long id = fixer.getId();
            if (!applies.contains(id)) {
                continue;
            }
            T: for (SpiritFixConfiguration.Transformer transformer : fixer.getTransformers()) {
                Pattern pattern = transformer.getPattern();
                if (data != null) {
                    for (SpiritFixConfiguration.Mapping mapping : transformer.getMappings()) {
                        String from = mapping.getFrom();
                        for (Map.Entry<String, String> entry : data.entrySet()) {
                            from = from.replace("${" + entry.getKey() + "}", entry.getValue());
                        }
                        try {
                            context.put(mapping.getInto(), new Expression(data.get(from)).calculate());
                        } catch (RuntimeException e) {
                            Log.trace(() -> StackTraceUtils.makeThrowableDetails(e));
                        }
                    }
                }
                switch (transformer.getType()) {
                    case DISPLAY_NAME:
                        if (itemMeta == null || !pattern.matcher(itemMeta.getDisplayName()).find()) {
                            continue;
                        }
                        break;
                    case NEIGE_ID:
                        if (neigeId == null || !pattern.matcher(neigeId).find()) {
                            continue;
                        }
                        break;
                    default:
                        continue;
                }
                for (Expression condition : transformer.getConditions()) {
                    if (!condition.isTrue(context)) {
                        continue T;
                    }
                }
                for (SpiritFixConfiguration.Transform transform : transformer.getTransforms()) {
                    Integer index = transform.getIndex();
                    if (index == null) {
                        index = 0;
                    }
                    pattern = transform.getPattern();
                    String replacement = transform.getReplacement();
                    Expression algorithm = transform.getAlgorithm();
                    String regex = pattern.pattern();
                    SpiritFixConfiguration.Datatype datatype = transform.getDatatype();
                    if (datatype == null) {
                        datatype = SpiritFixConfiguration.Datatype.LONG;
                    }
                    switch (transform.getType()) {
                        case LORE:
                            if (lore == null || lore.isEmpty()) {
                                continue;
                            }
                            for (int i = 0; i < lore.size(); i++) {
                                String line = lore.get(i);
                                if (!pattern.matcher(line).find()) {
                                    continue;
                                }
                                context.put("val", new Expression(line.replaceFirst(regex, "$" + index)).calculate(context));
                                Number result = algorithm.calculate(context);
                                context.remove("val");
                                lore.set(i,
                                        line.replaceFirst(regex, replacement.replace("${result}", datatype.asString(result))));
                            }
                            break;
                        case NEIGE_DATA:
                            String source = transform.getSource();
                            if (source == null) {
                                throw new SpiritFixException("类型为 NEIGE_DATA 的转换必须指定一个 source 值。");
                            }
                            if (data == null || data.isEmpty()) {
                                continue;
                            }
                            for (Map.Entry<String, String> entry : data.entrySet()) {
                                source = source.replace("${" + entry.getKey() + "}", entry.getValue());
                            }
                            if (!data.containsKey(source)) {
                                continue;
                            }
                            String line = data.get(source);
                            if (!pattern.matcher(line).find()) {
                                continue;
                            }
                            context.put("val", new Expression(line.replaceFirst(regex, "$" + index)).calculate(context));
                            Number result = algorithm.calculate(context);
                            context.remove("val");
                            data.put(source,
                                    line.replaceFirst(regex, replacement.replace("${result}", datatype.asString(result))));
                            break;
                    }
                }
            }
            list.add(new NBTTagLong(id));
        }
        if (data != null) {
            neigeItems.set("data", new NBTTagString(new String(codec.serialize(data))));
        }
        tag.set(ID, list);
        nms.setTag(tag);
        itemStack = CraftItemStack.asBukkitCopy(nms);
        if (lore != null) {
            itemMeta = itemStack.getItemMeta();
            itemMeta.setLore(lore);
            itemStack.setItemMeta(itemMeta);
        }
        return itemStack;
    }

    private boolean applyFixers(
            Class<?> eventType, @NotNull Player player, @NotNull Slot slot, @Nullable ItemStack itemStack) {
        if (itemStack == null || Material.AIR.equals(itemStack.getType())) {
            return false;
        }
        if (flag.get()) {
            return false;
        }
        boolean changed = false;
        try {
            flag.set(true);
            SpiritFixConfiguration configuration = this.configuration.get();
            if (configuration == null) {
                return changed;
            }
            List<SpiritFixConfiguration.Fixer> fixers = configuration.getFixers();
            net.minecraft.server.v1_12_R1.ItemStack nmsCopy = CraftItemStack.asNMSCopy(itemStack);
            NBTTagCompound tag = nmsCopy.getTag();
            if (tag != null) {
                List<Long> list = tag.getList(ID, new NBTTagLong(0L).getTypeId()).list.stream().map(it -> ((NBTTagLong) it).d()).collect(Collectors.toList());
                if (list.isEmpty()) {
                    tag.remove(ID);
                    nmsCopy.setTag(tag);
                    itemStack = CraftItemStack.asBukkitCopy(nmsCopy);
                    slot.setItemStack(player, itemStack);
                    changed = true;
                } else {
                    Set<Long> collect = fixers.stream().map(SpiritFixConfiguration.Fixer::getId).collect(Collectors.toSet());
                    if (list.removeIf(it -> !collect.contains(it))) {
                        if (list.isEmpty()) {
                            tag.remove(ID);
                        } else {
                            NBTTagList tagList = new NBTTagList();
                            list.forEach(it -> tagList.add(new NBTTagLong(it)));
                            tag.set(ID, tagList);
                        }
                        nmsCopy.setTag(tag);
                        itemStack = CraftItemStack.asBukkitCopy(nmsCopy);
                        slot.setItemStack(player, itemStack);
                        changed = true;
                    }
                }
            }
            if (fixers.isEmpty()) {
                return changed;
            }
            Map<String, Number> context = SpiritFixConfiguration.Variable.parseExpressionContext(player, configuration.getVariables());
            if (tag != null) {
                String yeeGem = tag.getString("YeeGem");
                if (!yeeGem.isEmpty()) {
                    if (yeeGem.contains("null")) {
                        tag.setString("YeeGem", yeeGem
                                .replaceAll("(\\[)\\n {2}null,(\\n)", "$1$2")
                                .replaceAll("(,)\\n {2}null(\\n])", "$2")
                                .replaceAll("(,\\n) {2}null,(\\n)", "$1")
                        );
                        nmsCopy.setTag(tag);
                        itemStack = CraftItemStack.asBukkitCopy(nmsCopy);
                        slot.setItemStack(player, itemStack);
                        changed = true;
                    }
                }
            }
            IYeeGemAPI gem = YeeGem.API;
            List<GemSlot> gemSlots = gem.getGemSlots(itemStack);
            if (gemSlots.isEmpty()) {
                ItemStack fixed = fix(fixers, context, player, itemStack);
                if (fixed != null) {
                    slot.setItemStack(player, fixed);
                    return true;
                }
                return changed;
            }
            List<GemTag> gemTags = new ArrayList<>(gemSlots.size());
            for (GemSlot gemSlot : gemSlots) {
                if (gemSlot == null) {
                    continue;
                }
                GemTag gemTag = gemSlot.getGemTag();
                if (gemTag == null) {
                    continue;
                }
                ItemStack fixed = fix(fixers, new LinkedHashMap<>(context), player, gemTag.getRawGemItem());
                if (fixed == null) {
                    continue;
                }
                gemTag.setRawGem(ItemUtil.INSTANCE.serializeToBase64(fixed));
                gemTags.add(gemTag);
            }
            if (!gemTags.isEmpty()) {
                gem.setGems(itemStack, gemTags);
                slot.setItemStack(player, itemStack);
                return true;
            }
        } catch (Throwable e) {
            Log.error(e);
        } finally {
            flag.remove();
        }
        return changed;
    }

    private static final class NeigeItemGiveSlot extends AbstractSlot {

        public static final String NAMESPACE = "neige";
        public static final String CODE = "item_give";
        private final ItemGiveEvent event;

        public NeigeItemGiveSlot(@NotNull ItemGiveEvent event) {
            super(NAMESPACE, CODE);
            this.event = event;
        }

        @Override
        public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
            event.setItemStack(itemStack);
        }

        @NotNull
        @Override
        public ItemStack getItemStack(@NotNull Player player) {
            return event.getItemStack();
        }
    }

    private static final class NeigeItemPackGiveSlot extends AbstractSlot {

        public static final String NAMESPACE = "neige";
        public static final String CODE = "item_pack_give";
        private final ItemPackGiveEvent event;
        private final int index;

        public NeigeItemPackGiveSlot(@NotNull ItemPackGiveEvent event, int index) {
            super(NAMESPACE, CODE);
            this.event = event;
            this.index = index;
        }

        @Override
        public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
            event.getItemStacks().set(index, itemStack);
        }

        @NotNull
        @Override
        public ItemStack getItemStack(@NotNull Player player) {
            return event.getItemStacks().get(index);
        }
    }

    private static final class NeigeItemDropSlot extends AbstractSlot {

        public static final String NAMESPACE = "neige";
        public static final String CODE = "item_drop";
        private final ItemDropEvent event;

        public NeigeItemDropSlot(@NotNull ItemDropEvent event) {
            super(NAMESPACE, CODE);
            this.event = event;
        }

        @Override
        public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
            event.setItemStack(itemStack);
        }

        @NotNull
        @Override
        public ItemStack getItemStack(@NotNull Player player) {
            return event.getItemStack();
        }
    }

    private static final class NeigeItemPackDropSlot extends AbstractSlot {

        public static final String NAMESPACE = "neige";
        public static final String CODE = "item_pack_drop";
        private final ItemPackDropEvent event;
        private final int index;

        public NeigeItemPackDropSlot(@NotNull ItemPackDropEvent event, int index) {
            super(NAMESPACE, CODE);
            this.event = event;
            this.index = index;
        }

        @Override
        public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
            event.getItemStacks().set(index, itemStack);
        }

        @NotNull
        @Override
        public ItemStack getItemStack(@NotNull Player player) {
            return event.getItemStacks().get(index);
        }
    }

    private static final class MinecraftInventoryClickSlot extends AbstractSlot {

        public static final String NAMESPACE = MinecraftSlot.NAMESPACE;
        public static final String CODE = "inventory_click";
        private final InventoryClickEvent event;

        public MinecraftInventoryClickSlot(@NotNull InventoryClickEvent event) {
            super(NAMESPACE, CODE);
            this.event = event;
        }

        @Override
        public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
            event.setCurrentItem(itemStack);
        }

        @NotNull
        @Override
        public ItemStack getItemStack(@NotNull Player player) {
            return event.getCurrentItem();
        }
    }

    private static final class MinecraftSwapHandSlot extends AbstractSlot {

        public static final String NAMESPACE = MinecraftSlot.NAMESPACE;
        public static final String CODE = "swap_hand";
        private final PlayerSwapHandItemsEvent event;

        public MinecraftSwapHandSlot(@NotNull PlayerSwapHandItemsEvent event) {
            super(NAMESPACE, CODE);
            this.event = event;
        }

        @Override
        public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
            event.setMainHandItem(itemStack);
        }

        @NotNull
        @Override
        public ItemStack getItemStack(@NotNull Player player) {
            return event.getMainHandItem();
        }
    }

    private static final class MinecraftPickupSlot extends AbstractSlot {

        public static final String NAMESPACE = MinecraftSlot.NAMESPACE;
        public static final String CODE = "pickup";
        private final EntityPickupItemEvent event;

        public MinecraftPickupSlot(@NotNull EntityPickupItemEvent event) {
            super(NAMESPACE, CODE);
            this.event = event;
        }

        @Override
        public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
            event.getItem().setItemStack(itemStack);
        }

        @NotNull
        @Override
        public ItemStack getItemStack(@NotNull Player player) {
            return event.getItem().getItemStack();
        }
    }

    private static final class MinecraftDropSlot extends AbstractSlot {

        public static final String NAMESPACE = MinecraftSlot.NAMESPACE;
        public static final String CODE = "drop";
        private final PlayerDropItemEvent event;

        public MinecraftDropSlot(@NotNull PlayerDropItemEvent event) {
            super(NAMESPACE, CODE);
            this.event = event;
        }

        @Override
        public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
            event.getItemDrop().setItemStack(itemStack);
        }

        @NotNull
        @Override
        public ItemStack getItemStack(@NotNull Player player) {
            return event.getItemDrop().getItemStack();
        }
    }

    private static final class MinecraftPlayerInventorySlot extends AbstractSlot {

        public static final String NAMESPACE = MinecraftSlot.NAMESPACE;
        public static final String CODE = "player_inventory";
        private final PlayerInventory inventory;
        private final int index;

        public MinecraftPlayerInventorySlot(@NotNull PlayerInventory inventory, int index) {
            super(NAMESPACE, CODE);
            this.inventory = inventory;
            this.index = index;
        }

        @Override
        public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
            inventory.setItem(index, itemStack);
        }

        @NotNull
        @Override
        public ItemStack getItemStack(@NotNull Player player) {
            return inventory.getItem(index);
        }
    }
}
