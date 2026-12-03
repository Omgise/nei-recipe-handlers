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
package craftedMods.recipes.provider;

import java.util.*;
import java.util.function.Consumer;

import org.apache.logging.log4j.Logger;

import codechicken.nei.PositionedStack;
import codechicken.nei.event.NEIRegisterHandlerInfosEvent;
import codechicken.nei.recipe.*;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Fills in the NEI tab icons of handlers which ended up without a usable one.
 * <p>
 * NEI draws a handler's tab from its {@link HandlerInfo}, which comes from one of
 * three places: the {@code handlers.csv} shipped in the NEI jar, a
 * {@code registerHandlerInfo} IMC message, or a mod listening to
 * {@link NEIRegisterHandlerInfosEvent}. Everything else renders as a text-only tab.
 * <p>
 * Two things go wrong in practice:
 * <ul>
 * <li>the handler has no info at all - NEI then shows the tab title only;</li>
 * <li>the info points at an item that does not exist in this pack. NEI's own CSV was
 * written for GTNH, so e.g. the Immersive Engineering arc furnace tabs point at
 * TerraFirmaCraft ingots, which silently resolve to nothing here.</li>
 * </ul>
 * Both are handled the same way: work out a sensible stack and register it.
 * <p>
 * The icon is taken from, in order:
 * <ol>
 * <li>NEI's catalyst table - a handler's catalyst is the machine its recipes are made
 * in, which is exactly what the tab should show;</li>
 * <li>a block or item whose registry name matches the handler's name, used only when
 * the match is unique.</li>
 * </ol>
 * Nothing is guessed silently: the returned {@link Report} names every handler that
 * was filled in, every one that was corrected and every one that is still without an
 * icon, so a wrong or missing icon can be traced straight from the log.
 *
 * @author Omgise (unofficial GTNH-support branch)
 */
public final class HandlerInfoFiller
{

    /**
     * Below this length a registry name match is too likely to be a coincidence.
     */
    private static final int MIN_TOKEN_LENGTH = 4;

    private HandlerInfoFiller ()
    {
    }

    /**
     * What the pass did, for logging.
     */
    public static final class Report
    {

        public int handlerCount;
        public int alreadyOk;
        public final List<String> filled = new ArrayList<> ();
        public final List<String> corrected = new ArrayList<> ();
        public final List<String> empty = new ArrayList<> ();

        /**
         * @return How many handler infos were added or corrected
         */
        public int fixed ()
        {
            return filled.size () + corrected.size ();
        }

        public void log (Logger logger)
        {
            logger.info ("=== NEI handler icon report ===");
            logger.info (handlerCount + " handlers, " + alreadyOk + " already had an icon, " + filled.size ()
                + " were filled in, " + corrected.size () + " were corrected, " + empty.size ()
                + " still have none");

            for (String line : filled)
            {
                logger.info ("  [filled]    " + line);
            }
            for (String line : corrected)
            {
                logger.info ("  [corrected] " + line);
            }
            for (String line : empty)
            {
                logger.info ("  [EMPTY]     " + line);
            }

            if (!empty.isEmpty ())
            {
                logger.info ("The [EMPTY] entries are the tabs that render without an icon.");
            }
        }
    }

    /**
     * Registers a tab icon for every handler that has none, or whose icon item does
     * not exist in this pack.
     *
     * @param sink
     *            Where the new handler infos go - {@code NEIRegisterHandlerInfosEvent::registerHandlerInfo}
     *            while NEI is collecting them, or {@code GuiRecipeTab.handlerMap} when it
     *            is called later
     * @param logger
     *            The logger to report to
     * @return What the pass did
     */
    public static Report fillMissing (Consumer<HandlerInfo> sink, Logger logger)
    {
        Report report = new Report ();
        Collection<IRecipeHandler> handlers = collectRegisteredHandlers ();
        Set<String> visited = new HashSet<> ();

        for (IRecipeHandler handler : handlers)
        {
            String handlerId;
            try
            {
                handlerId = handler.getHandlerId ();
            }
            catch (Throwable t)
            {
                // A handler that can't even report its id is not worth crashing over
                logger.debug ("Skipped a handler which failed to report its id", t);
                continue;
            }

            if (handlerId == null || handlerId.isEmpty () || !visited.add (handlerId))
                continue;

            report.handlerCount++;

            try
            {
                HandlerInfo existing = findExistingInfo (handler, handlerId);
                if (existing != null && existing.hasImageOrItem ())
                {
                    report.alreadyOk++;
                    continue;
                }

                String overlayId = overlayIdOf (handler);
                ItemStack icon = findIcon (handler, handlerId, overlayId, logger);

                if (icon == null)
                {
                    report.empty.add (describe (handler, handlerId, overlayId) + " (tried \""
                        + tokenOf (handlerId, overlayId) + "\")");
                    continue;
                }

                String registryName = registryNameOf (icon);
                if (registryName == null)
                {
                    report.empty.add (describe (handler, handlerId, overlayId) + " (icon has no registry name)");
                    continue;
                }

                int separatorIndex = registryName.indexOf (':');
                String modId = separatorIndex > 0 ? registryName.substring (0, separatorIndex) : "minecraft";

                HandlerInfo.Builder builder = new HandlerInfo.Builder (handlerId, modNameOf (modId), modId);
                builder.setDisplayStack (icon);
                sink.accept (builder.build ());

                String line = describe (handler, handlerId, overlayId) + " -> " + registryName;
                if (existing != null)
                {
                    report.corrected.add (line + " (its handler info had an unusable icon)");
                }
                else
                {
                    report.filled.add (line);
                }
            }
            catch (Throwable t)
            {
                report.empty.add (describe (handler, handlerId, null) + " (error: " + t + ")");
                logger.warn ("Couldn't work out a NEI tab icon for the handler \"" + handlerId + "\"", t);
            }
        }

        return report;
    }

    private static String describe (IRecipeHandler handler, String handlerId, String overlayId)
    {
        String title;
        try
        {
            title = handler.getRecipeName ();
        }
        catch (Throwable t)
        {
            title = "<title unavailable>";
        }
        return handlerId + " \"" + title + "\"" + (overlayId != null ? " [id " + overlayId + "]" : "");
    }

    /**
     * @return Every handler NEI currently has registered, crafting and usage alike
     */
    private static Collection<IRecipeHandler> collectRegisteredHandlers ()
    {
        List<IRecipeHandler> handlers = new ArrayList<> ();
        addAll (handlers, GuiCraftingRecipe.craftinghandlers);
        addAll (handlers, GuiCraftingRecipe.serialCraftingHandlers);
        addAll (handlers, GuiUsageRecipe.usagehandlers);
        addAll (handlers, GuiUsageRecipe.serialUsageHandlers);
        return handlers;
    }

    private static void addAll (Collection<IRecipeHandler> target, Collection<? extends IRecipeHandler> source)
    {
        if (source != null)
        {
            target.addAll (source);
        }
    }

    private static String overlayIdOf (IRecipeHandler handler)
    {
        return handler instanceof TemplateRecipeHandler ? handler.getOverlayIdentifier () : null;
    }

    /**
     * @return The handler info NEI currently has for the handler, or null
     */
    private static HandlerInfo findExistingInfo (IRecipeHandler handler, String handlerId)
    {
        // Mirrors GuiRecipeTab#getHandlerInfo: the class name is looked up first, the
        // overlay identifier only as a fallback
        return GuiRecipeTab.getHandlerInfo (handlerId, overlayIdOf (handler));
    }

    private static ItemStack findIcon (IRecipeHandler handler, String handlerId, String overlayId, Logger logger)
    {
        ItemStack catalyst = findCatalystIcon (handler);
        if (catalyst != null)
            return catalyst;

        String token = tokenOf (handlerId, overlayId);
        if (token == null)
            return null;

        ItemStack byName = findUniqueRegistryMatch (token);
        if (byName == null)
        {
            logger.debug ("No unique block or item is named like \"" + token + "\" (handler \"" + handlerId + "\")");
        }
        return byName;
    }

    /**
     * @return The first catalyst of the handler, or null if it has none
     */
    private static ItemStack findCatalystIcon (IRecipeHandler handler)
    {
        List<PositionedStack> catalysts = RecipeCatalysts.getRecipeCatalysts (handler);
        if (catalysts == null)
            return null;

        for (PositionedStack catalyst : catalysts)
        {
            if (catalyst == null || catalyst.items == null || catalyst.items.length == 0)
                continue;
            ItemStack stack = catalyst.items[0];
            if (stack != null && stack.getItem () != null)
                return stack;
        }

        return null;
    }

    /**
     * Derives a name to look for in the block/item registries from the handler's
     * identifiers, e.g. {@code metallurgy.alloyer} or
     * {@code com.teammetallurgy.metallurgy.nei.AlloyerHandler} both become
     * {@code alloyer}.
     */
    private static String tokenOf (String handlerId, String overlayId)
    {
        String source = overlayId != null && !overlayId.isEmpty () ? overlayId : handlerId;
        if (source == null)
            return null;

        int separatorIndex = Math.max (source.lastIndexOf ('.'), source.lastIndexOf ('/'));
        String token = separatorIndex >= 0 ? source.substring (separatorIndex + 1) : source;

        if (token.regionMatches (true, 0, "NEI", 0, 3))
        {
            token = token.substring (3);
        }
        if (token.toLowerCase (Locale.ROOT).endsWith ("recipehandler"))
        {
            token = token.substring (0, token.length () - "recipehandler".length ());
        }
        else if (token.toLowerCase (Locale.ROOT).endsWith ("handler"))
        {
            token = token.substring (0, token.length () - "handler".length ());
        }

        token = token.toLowerCase (Locale.ROOT).replaceAll ("[^a-z0-9]", "");
        return token.length () >= MIN_TOKEN_LENGTH ? token : null;
    }

    /**
     * @return The single block (or item) whose registry name matches the token, or
     *         null if there is no match or more than one
     */
    private static ItemStack findUniqueRegistryMatch (String token)
    {
        ItemStack blockMatch = findUniqueMatch (token, true);
        return blockMatch != null ? blockMatch : findUniqueMatch (token, false);
    }

    private static ItemStack findUniqueMatch (String token, boolean blocks)
    {
        Collection<?> keys = blocks ? Block.blockRegistry.getKeys () : Item.itemRegistry.getKeys ();
        if (keys == null)
            return null;

        Object match = null;
        for (Object key : keys)
        {
            if (key == null)
                continue;
            String registryName = key.toString ();
            int separatorIndex = registryName.indexOf (':');
            String path = separatorIndex >= 0 ? registryName.substring (separatorIndex + 1) : registryName;
            path = path.toLowerCase (Locale.ROOT);

            if (!path.equals (token) && !path.endsWith (token))
                continue;
            if (match != null)
                return null; // ambiguous
            match = key;
        }

        if (match == null)
            return null;

        Object object = blocks ? Block.blockRegistry.getObject (match.toString ())
            : Item.itemRegistry.getObject (match.toString ());
        if (object instanceof Block)
            return new ItemStack ((Block) object);
        if (object instanceof Item)
            return new ItemStack ((Item) object);
        return null;
    }

    private static String registryNameOf (ItemStack stack)
    {
        Object registryName = Item.itemRegistry.getNameForObject (stack.getItem ());
        return registryName != null ? registryName.toString () : null;
    }

    private static String modNameOf (String modId)
    {
        if ("minecraft".equals (modId))
            return "Minecraft";
        ModContainer container = Loader.instance ().getIndexedModList ().get (modId);
        return container != null ? container.getName () : modId;
    }

}
