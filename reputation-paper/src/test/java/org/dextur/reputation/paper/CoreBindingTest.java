package org.dextur.reputation.paper;

import java.util.List;
import org.bukkit.Server;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;
import org.dexturcore.api.CoreApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class CoreBindingTest {
    private final DexturReputationPlugin plugin = mock(DexturReputationPlugin.class);
    private final ServicesManager services = mock(ServicesManager.class);
    private final Plugin owner = mock(Plugin.class);
    private final CoreApi api = mock(CoreApi.class);

    @BeforeEach void setup() {
        var server = mock(Server.class);
        var plugins = mock(PluginManager.class);
        when(plugin.getServer()).thenReturn(server);
        when(server.getPluginManager()).thenReturn(plugins);
        when(server.getServicesManager()).thenReturn(services);
        when(plugins.getPlugin("DexturCore")).thenReturn(owner);
        when(owner.getName()).thenReturn("DexturCore");
        when(owner.isEnabled()).thenReturn(true);
    }

    @Test void missingAndDuplicateRegistrationsRejectBeforeUsingProvider() {
        var entry = new RegisteredServiceProvider<>(CoreApi.class, api, ServicePriority.Normal, owner);
        when(services.getRegistrations(CoreApi.class)).thenReturn(List.of());
        assertThrows(IllegalStateException.class, () -> new CoreBinding(plugin));
        when(services.getRegistrations(CoreApi.class)).thenReturn(List.of(entry, entry));
        assertThrows(IllegalStateException.class, () -> new CoreBinding(plugin));
        verifyNoInteractions(api);
    }

    @Test void anotherOwnerWithTheSameNameCannotSubstituteTheRegistration() {
        var other = mock(Plugin.class);
        when(other.getName()).thenReturn("DexturCore");
        var entry = new RegisteredServiceProvider<>(CoreApi.class, api, ServicePriority.Highest, other);
        when(services.getRegistrations(CoreApi.class)).thenReturn(List.of(entry));
        assertThrows(IllegalStateException.class, () -> new CoreBinding(plugin));
        verifyNoInteractions(api);
    }
}
