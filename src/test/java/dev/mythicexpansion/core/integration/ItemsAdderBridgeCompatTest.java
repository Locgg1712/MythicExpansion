package dev.mythicexpansion.core.integration;

import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ItemsAdderBridgeCompatTest {

    @Test
    void copiesCustomModelDataComponentWhenHasMethodIsAvailable() {
        ItemMeta src = mock(ItemMeta.class);
        ItemMeta dst = mock(ItemMeta.class);
        CustomModelDataComponent comp = mock(CustomModelDataComponent.class);

        when(src.hasCustomModelDataComponent()).thenReturn(true);
        when(src.getCustomModelDataComponent()).thenReturn(comp);

        assertTrue(ItemsAdderBridge.copyCustomModelDataComponent(src, dst));
        verify(dst).setCustomModelDataComponent(comp);
    }

    @Test
    void fallsBackToNonEmptyComponentWhenHasMethodMissingOnPaper1214() {
        ItemMeta src = mock(ItemMeta.class);
        ItemMeta dst = mock(ItemMeta.class);
        CustomModelDataComponent comp = mock(CustomModelDataComponent.class);

        when(src.hasCustomModelDataComponent()).thenThrow(new NoSuchMethodError("hasCustomModelDataComponent"));
        when(src.getCustomModelDataComponent()).thenReturn(comp);
        when(comp.getFloats()).thenReturn(List.of());
        when(comp.getFlags()).thenReturn(List.of());
        when(comp.getStrings()).thenReturn(List.of("amethyst_spear"));
        when(comp.getColors()).thenReturn(List.of());

        assertTrue(ItemsAdderBridge.copyCustomModelDataComponent(src, dst));
        verify(dst).setCustomModelDataComponent(comp);
    }

    @Test
    void returnsFalseOnPaper1214FallbackWhenComponentIsEmpty() {
        ItemMeta src = mock(ItemMeta.class);
        ItemMeta dst = mock(ItemMeta.class);
        CustomModelDataComponent comp = mock(CustomModelDataComponent.class);

        when(src.hasCustomModelDataComponent()).thenThrow(new NoSuchMethodError("hasCustomModelDataComponent"));
        when(src.getCustomModelDataComponent()).thenReturn(comp);
        when(comp.getFloats()).thenReturn(List.of());
        when(comp.getFlags()).thenReturn(List.of());
        when(comp.getStrings()).thenReturn(List.of());
        when(comp.getColors()).thenReturn(List.of());

        assertFalse(ItemsAdderBridge.copyCustomModelDataComponent(src, dst));
        verify(dst, never()).setCustomModelDataComponent(comp);
    }
}
