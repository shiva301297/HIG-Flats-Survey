package in.home.tvlauncher;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Finds Android TV boxes on the home network. Blocks, so call it off the main thread. */
final class BoxFinder {
    private static final long SEARCH_MS = 6000;

    private BoxFinder() {}

    /** Maps each box's name to its address, leaving out this TV. Stops early once wanted is found. */
    static Map<String, String> find(Context context, String wanted) throws InterruptedException {
        NsdManager nsd = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        Map<String, String> boxes = new LinkedHashMap<>();
        if (nsd == null) return boxes;
        BlockingQueue<NsdServiceInfo> found = new LinkedBlockingQueue<>();
        NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            @Override
            public void onServiceFound(NsdServiceInfo service) {
                found.add(service);
            }

            @Override
            public void onServiceLost(NsdServiceInfo service) {}

            @Override
            public void onDiscoveryStarted(String type) {}

            @Override
            public void onDiscoveryStopped(String type) {}

            @Override
            public void onStartDiscoveryFailed(String type, int error) {}

            @Override
            public void onStopDiscoveryFailed(String type, int error) {}
        };
        nsd.discoverServices("_androidtvremote2._tcp", NsdManager.PROTOCOL_DNS_SD, listener);
        try {
            long end = System.currentTimeMillis() + SEARCH_MS;
            long left;
            while ((left = end - System.currentTimeMillis()) > 0) {
                NsdServiceInfo service = found.poll(left, TimeUnit.MILLISECONDS);
                if (service == null) break;
                InetAddress address = resolve(nsd, service);
                if (address == null || isThisTv(address)) continue;
                boxes.put(service.getServiceName(), address.getHostAddress());
                if (service.getServiceName().equals(wanted)) break;
            }
        } finally {
            try {
                nsd.stopServiceDiscovery(listener);
            } catch (IllegalArgumentException neverStarted) {
                // Nothing to stop.
            }
        }
        return boxes;
    }

    // Older Android versions can only resolve one service at a time, so wait for each.
    private static InetAddress resolve(NsdManager nsd, NsdServiceInfo service)
            throws InterruptedException {
        InetAddress[] result = new InetAddress[1];
        CountDownLatch done = new CountDownLatch(1);
        nsd.resolveService(service, new NsdManager.ResolveListener() {
            @Override
            public void onServiceResolved(NsdServiceInfo resolved) {
                result[0] = resolved.getHost();
                done.countDown();
            }

            @Override
            public void onResolveFailed(NsdServiceInfo failed, int error) {
                done.countDown();
            }
        });
        return done.await(3, TimeUnit.SECONDS) ? result[0] : null;
    }

    private static boolean isThisTv(InetAddress address) {
        try {
            return NetworkInterface.getByInetAddress(address) != null;
        } catch (SocketException e) {
            return false;
        }
    }
}
