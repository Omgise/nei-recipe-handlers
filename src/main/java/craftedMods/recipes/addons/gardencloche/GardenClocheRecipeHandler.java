/*******************************************************************************
 * Copyright (C) 2020 CraftedMods (see https://github.com/CraftedMods)
 * 
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 ******************************************************************************/
package craftedMods.recipes.addons.gardencloche;

import java.util.*;

import craftedMods.recipes.api.*;
import craftedMods.recipes.api.utils.RecipeHandlerRendererUtils;
import craftedMods.recipes.base.AbstractRecipeHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.registry.GameRegistry;
import excsi.gardencloche.common.handlers.AbstractPlantHandler;
import excsi.gardencloche.common.registry.GardenClocheRegistry;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

/**
 * NEI category for the Garden Cloche backport (modId {@code gardencloche}).
 * <p>
 * The mod keeps all of its crops in the public
 * {@link GardenClocheRegistry#plantHandlers} map and never exposes them to NEI,
 * so without this handler the only way to find out what a cloche can grow was to
 * try it. Every entry there is a seed/soil pair plus the drops it yields.
 *
 * @author Omgise (unofficial GTNH-support branch)
 */
@RegisteredHandler
public class GardenClocheRecipeHandler extends AbstractRecipeHandler<ClocheRecipe>
{

    public static final String MODID = "gardencloche";

    private static final int SOIL_X = 26, SOIL_Y = 20;
    private static final int SEED_X = 44, SEED_Y = 20;
    private static final int OUTPUT_X = 86, OUTPUT_Y = 20;
    private static final int OUTPUT_SPACING = 18;
    private static final int MAX_OUTPUTS_PER_ROW = 4;

    private final GardenClocheRecipeHandlerRenderer renderer = new GardenClocheRecipeHandlerRenderer ();

    public GardenClocheRecipeHandler ()
    {
        super ("gardencloche.cloche");
    }

    /**
     * The cloche block is registered by the mod during its own init phase. If this
     * handler runs first (or the mod is missing entirely) there is simply no icon -
     * the handler itself still works, NEI just falls back to a text tab.
     */
    @Override
    public Optional<ItemStack> getIcon ()
    {
        if (!Loader.isModLoaded (MODID))
            return Optional.empty ();
        Block cloche = GameRegistry.findBlock (MODID, "gardenCloche");
        return cloche == null ? Optional.empty () : Optional.of (new ItemStack (cloche));
    }

    @Override
    public Collection<ClocheRecipe> loadSimpleStaticRecipes ()
    {
        if (!Loader.isModLoaded (MODID))
            return Collections.emptyList ();

        Collection<ClocheRecipe> recipes = new ArrayList<> ();

        for (AbstractPlantHandler plantHandler : GardenClocheRegistry.plantHandlers.values ())
        {
            if (plantHandler == null || plantHandler.handlerSeed == null || plantHandler.drops == null)
                continue;
            recipes.add (new ClocheRecipe (plantHandler.handlerSeed, plantHandler.seedSoil, plantHandler.drops));
        }

        return recipes;
    }

    @Override
    public List<RecipeItemSlot> getSlotsForRecipeItems (ClocheRecipe recipe, EnumRecipeItemRole role)
    {
        List<RecipeItemSlot> slots = new ArrayList<> ();

        switch (role)
        {
            case INGREDIENT:
                slots.add (createRecipeItemSlot (SOIL_X, SOIL_Y));
                slots.add (createRecipeItemSlot (SEED_X, SEED_Y));
                break;
            case RESULT:
                for (int i = 0; i < Math.min (recipe.getRecipeItems (EnumRecipeItemRole.RESULT).size (),
                    MAX_OUTPUTS_PER_ROW); i++)
                {
                    slots.add (createRecipeItemSlot (OUTPUT_X + i * OUTPUT_SPACING, OUTPUT_Y));
                }
                break;
            default:
                break;
        }

        return slots;
    }

    @Override
    @SuppressWarnings("unchecked")
    public GardenClocheRecipeHandlerRenderer getRenderer ()
    {
        return renderer;
    }

    @Override
    public int getRecipesPerPage ()
    {
        return 4;
    }

    @Override
    public int getDefaultOrder ()
    {
        return 2000;
    }

    public class GardenClocheRecipeHandlerRenderer
        implements RecipeHandlerRenderer<GardenClocheRecipeHandler, ClocheRecipe>
    {

        @Override
        public void renderBackground (GardenClocheRecipeHandler handler, ClocheRecipe recipe, int cycleticks)
        {
            RecipeHandlerRendererUtils utils = RecipeHandlerRendererUtils.getInstance ();
            // Panel
            utils.drawRectangle (0, 0, 160, 42, 0xFFC6C6C6);
            utils.drawRectangle (1, 1, 158, 40, 0xFF8B8B8B);
            utils.drawRectangle (2, 2, 156, 38, 0xFFC6C6C6);
            // Slot wells
            utils.drawRectangle (SOIL_X - 1, SOIL_Y - 1, 18, 18, 0xFF8B8B8B);
            utils.drawRectangle (SEED_X - 1, SEED_Y - 1, 18, 18, 0xFF8B8B8B);
            for (int i = 0; i < MAX_OUTPUTS_PER_ROW; i++)
            {
                utils.drawRectangle (OUTPUT_X + i * OUTPUT_SPACING - 1, OUTPUT_Y - 1, 18, 18, 0xFF8B8B8B);
            }
            // Arrow
            utils.drawRectangle (64, 28, 14, 3, 0xFF555555);
            utils.drawRectangle (75, 25, 3, 9, 0xFF555555);
        }

        @Override
        public void renderForeground (GardenClocheRecipeHandler handler, ClocheRecipe recipe, int cycleticks)
        {
        }

    }

}
