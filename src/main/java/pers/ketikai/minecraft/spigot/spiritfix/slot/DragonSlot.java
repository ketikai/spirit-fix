/*
 *    item-score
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

package pers.ketikai.minecraft.spigot.spiritfix.slot;

import eos.moe.dragoncore.api.FutureSlotAPI;
import eos.moe.dragoncore.api.SlotAPI;
import java.util.concurrent.ExecutionException;
import lombok.NonNull;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import team.idealstate.sugar.logging.Log;
import team.idealstate.sugar.validate.annotation.NotNull;

public class DragonSlot extends AbstractSlot {

    public static final String NAMESPACE = "dragon";

    public DragonSlot(@NonNull String namespace, @NonNull String code) {
        super(namespace, code);
    }

    @Override
    public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
        FutureSlotAPI.setSlotItem(player, getCode(), itemStack, true);
    }

    @NotNull
    @Override
    public ItemStack getItemStack(@NotNull Player player) {
        String identifier = getCode();
        try {
            return FutureSlotAPI.getSlotItem(player, identifier).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            Log.error(e);
        }
        return SlotAPI.getCacheSlotItem(player, identifier);
    }
}
