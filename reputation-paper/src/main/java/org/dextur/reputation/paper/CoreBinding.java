package org.dextur.reputation.paper;

import java.util.Set;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicesManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.dextur.reputation.api.ReputationService;
import org.dexturcore.api.CoreApi;

/** Main thread only. The directory owns metadata, never a profile or a native provider. */
final class CoreBinding implements Listener {
    private static final CoreApi.Version MINIMUM = new CoreApi.Version(1, 0, 0);
    private static final CoreApi.Offer PROFILE = new CoreApi.Offer(
            "reputation.profile", new CoreApi.Version(1, 0, 0), Set.of("profile.get"));
    private final DexturReputationPlugin plugin;
    private final ServicesManager services;
    private final Plugin owner;
    private final RegisteredServiceProvider<CoreApi> registration;
    private ReputationService profiles;
    private Runnable unpublish;
    private boolean closed;

    CoreBinding(DexturReputationPlugin plugin) {
        this.plugin = plugin;
        services = plugin.getServer().getServicesManager();
        owner = plugin.getServer().getPluginManager().getPlugin("DexturCore");
        registration = unique(CoreApi.class);
        var loader = CoreApi.class.getClassLoader();
        if (owner == null || !"DexturCore".equals(owner.getName()) || registration.getPlugin() != owner
                || owner.getClass().getClassLoader() != loader || registration.getProvider().getClass().getClassLoader() != loader
                || JavaPlugin.getProvidingPlugin(CoreApi.class) != owner || getClass().getClassLoader() == loader) {
            throw new IllegalStateException("Invalid Core owner or class loader");
        }
        check();
    }

    private <T> RegisteredServiceProvider<T> unique(Class<T> type) {
        var entries = services.getRegistrations(type);
        if (entries.size() != 1 || services.getKnownServices().stream()
                .anyMatch(other -> other != type && other.getName().equals(type.getName()))) {
            throw new IllegalStateException("Missing or ambiguous " + type.getSimpleName());
        }
        return entries.iterator().next();
    }

    void check() {
        if (closed || !plugin.isEnabled() || !owner.isEnabled()
                || plugin.getServer().getPluginManager().getPlugin("DexturCore") != owner
                || unique(CoreApi.class) != registration || !registration.getProvider().version().supports(MINIMUM)) {
            throw new IllegalStateException("Core unavailable or incompatible");
        }
        if (profiles != null) {
            var current = unique(ReputationService.class);
            if (current.getPlugin() != plugin || current.getProvider() != profiles) {
                throw new IllegalStateException("Profile registration changed");
            }
        }
    }

    void publish(ReputationService service) {
        if (profiles != null) throw new IllegalStateException("Profile already advertised");
        profiles = service;
        check();
        var handle = registration.getProvider().publish(PROFILE);
        unpublish = handle::close;
    }

    void close() {
        closed = true;
        var release = unpublish;
        unpublish = null;
        if (release != null) release.run();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void disabling(PluginDisableEvent event) {
        if (!closed && event.getPlugin() == owner) plugin.coreFailed("Core disabled");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void registered(ServiceRegisterEvent event) {
        changed(event.getProvider().getService());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void unregistered(ServiceUnregisterEvent event) {
        changed(event.getProvider().getService());
    }

    private void changed(Class<?> type) {
        if (!closed && (type.getName().equals(CoreApi.class.getName())
                || profiles != null && type.getName().equals(ReputationService.class.getName()))) {
            try { check(); }
            catch (RuntimeException | LinkageError failure) { plugin.coreFailed(failure.getClass().getSimpleName()); }
        }
    }
}
