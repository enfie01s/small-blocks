package net.aristia.smallblocks;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.geysermc.geyser.api.item.custom.v2.CustomItemBedrockOptions;
import org.geysermc.geyser.api.item.custom.v2.CustomItemDefinition;
import org.geysermc.geyser.api.item.custom.v2.component.ItemDataComponent;
import org.geysermc.geyser.api.item.custom.v2.component.ItemDataComponentMap;
import org.geysermc.geyser.api.item.custom.v2.component.geyser.GeyserBlockPlacer;
import org.geysermc.geyser.api.item.custom.v2.component.geyser.GeyserItemDataComponents;
import org.geysermc.geyser.api.predicate.MinecraftPredicate;
import org.geysermc.geyser.api.predicate.PredicateStrategy;
import org.geysermc.geyser.api.predicate.context.item.ItemPredicateContext;
import org.geysermc.geyser.api.util.Identifier;

/**
 * An item for Bedrock with a block for a picture. Geyser's own builder only allows that for items the game doesn't
 * have, although Geyser itself handles it for any, so this adds it to what the builder makes.
 */
record Pictured(CustomItemDefinition item, GeyserBlockPlacer picture) implements CustomItemDefinition {
    @Override
    public ItemDataComponentMap components() {
        ItemDataComponentMap others = item.components();
        return new ItemDataComponentMap() {
            @Override
            @SuppressWarnings("unchecked") // the block placer's own type
            public <T> T get(ItemDataComponent<T> type) {
                return type == GeyserItemDataComponents.BLOCK_PLACER ? (T) picture : others.get(type);
            }

            @Override
            public Set<ItemDataComponent<?>> keySet() {
                Set<ItemDataComponent<?>> keys = new HashSet<>(others.keySet());
                keys.add(GeyserItemDataComponents.BLOCK_PLACER);
                return keys;
            }
        };
    }

    @Override
    public Identifier bedrockIdentifier() {
        return item.bedrockIdentifier();
    }

    @Override
    public String displayName() {
        return item.displayName();
    }

    @Override
    public Identifier model() {
        return item.model();
    }

    @Override
    public String icon() {
        return item.icon();
    }

    @Override
    public List<MinecraftPredicate<? super ItemPredicateContext>> predicates() {
        return item.predicates();
    }

    @Override
    public PredicateStrategy predicateStrategy() {
        return item.predicateStrategy();
    }

    @Override
    public int priority() {
        return item.priority();
    }

    @Override
    public CustomItemBedrockOptions bedrockOptions() {
        return item.bedrockOptions();
    }

    @Override
    public List<Identifier> removedComponents() {
        return item.removedComponents();
    }
}
