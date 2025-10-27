package bftsmart.demo.map.optimizedstatetransfer;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.OperatingSystemMXBean;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.logging.Level;
import java.util.logging.Logger;
import bftsmart.demo.map.MapMessage;
import bftsmart.demo.map.MapRequestType;
import bftsmart.tom.MessageContext;
import bftsmart.tom.ServiceReplica;
import bftsmart.tom.server.optimizedstatetransfer.OSTSingleRecoverable;

public class MapServer extends OSTSingleRecoverable {

	private Logger logger;
	private PerformanceMetrics metrics;
	private int skiplistSize;
	
    private static final long LOG_INTERVAL_MS = 1000;

	public MapServer(int id, int valueSize, int skiplistSize, boolean populateState, int cl, boolean sys_usage_monitor) {
		super(valueSize, skiplistSize, populateState, cl);
		this.skiplistSize = skiplistSize;
		metrics = new PerformanceMetrics(valueSize, id, true);
		logger = Logger.getLogger(MapServer.class.getName());
		new ServiceReplica(id, this, this);

		final String logFileName = String.format("/home/elia/bft-smarter/logs/system_usage_replica_%d.log", id);

		// Start background monitoring thread
        Thread systemMonitor = new Thread(() -> {
            MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();
            OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

            try (BufferedWriter writer = new BufferedWriter(new FileWriter(logFileName, true))) {
                while (true) {
                    // --- Memory ---
                    MemoryUsage heap = memoryBean.getHeapMemoryUsage();
                    double used = heap.getUsed() / (1024.0 * 1024.0);
					double committed = heap.getCommitted() / (1024.0 * 1024.0);
					double max = heap.getMax() / (1024.0 * 1024.0);


                    // --- CPU ---
                    double processCpuLoad = -1.0;
                    double systemCpuLoad = -1.0;

					if (osBean instanceof com.sun.management.OperatingSystemMXBean) {
						com.sun.management.OperatingSystemMXBean sunOsBean =
								(com.sun.management.OperatingSystemMXBean) osBean;

						processCpuLoad = sunOsBean.getProcessCpuLoad(); // 0.0–1.0, or <0 if unavailable
						systemCpuLoad = sunOsBean.getSystemCpuLoad();
					}

                    String timestamp = dateFormat.format(new Date());
                    String logLine = String.format(
                        "%s\t%.2f\t%.2f\t%.2f\t%.2f\t%.2f%n",
                        timestamp,
                        (processCpuLoad >= 0 ? processCpuLoad * 100 : -1),
                        (systemCpuLoad >= 0 ? systemCpuLoad * 100 : -1),
                        used, committed, max
                    );


                    writer.write(logLine);
                    writer.flush();

                    Thread.sleep(LOG_INTERVAL_MS);
                }
            } catch (IOException | InterruptedException e) {
                logger.severe("System monitoring thread stopped: " + e.getMessage());
                Thread.currentThread().interrupt();
            }
        }, "SystemMonitorThread");

		if (sys_usage_monitor){
			systemMonitor.setDaemon(true);
			systemMonitor.start();
		}

	}

	public static void main(String[] args) {
		if (args.length < 1) {
			System.out.println("Usage: demo.map.optimizedstatetransfer.MapServer <server id>");
			System.exit(-1);
		}
		new MapServer(
			Integer.parseInt(args[0]), 
			Integer.parseInt(args[1]), 
			Integer.parseInt(args[2]),
			Boolean.parseBoolean(args[3]),
			Integer.parseInt(args[4]),
			Boolean.parseBoolean(args[5])
		);
	}

	@Override
	public byte[] appExecuteOrdered(byte[] command, MessageContext msgCtx) {
		try {
			MapMessage<Integer, byte[]> response = new MapMessage<>();
			MapMessage<Integer, byte[]> request = MapMessage.fromBytes(command);
			MapRequestType cmd = request.getType();

			if(skiplistSize == 0) return MapMessage.toBytes(response);

			switch (cmd) {
				case PUT:
					//System.out.println("Received PUT request");
					// System.out.println("Received PUT - Key: " + request.getKey() + " Value: " + new String(request.getValue()));
					byte [] putRet = put(request.getKey(), request.getValue());
					response.setValue(putRet);
					return MapMessage.toBytes(response);
				case REMOVE:

					remove(request.getKey());

					return MapMessage.toBytes(response);
				case GET:
					// System.out.println("Received GET - Key: " + request.getKey());
					byte [] ret = get(request.getKey());

					if (ret != null) {
						response.setValue(ret);
					}
					return MapMessage.toBytes(response);
				case SIZE:
					// System.out.println("Received SIZE ");
					int size = size();
					response.setSize(size);
					return MapMessage.toBytes(response);
				default:
					break;

			}
		} catch (IOException | ClassNotFoundException ex) {
			logger.log(Level.SEVERE,"Failed to process ordered request", ex);
			return new byte[0];
		}
		finally{
			metrics.storeTP();
		}
		return new byte[0];
	}

	@Override
	public byte[] appExecuteUnordered(byte[] command, MessageContext msgCtx) {
		// try {
		// 	MapMessage<K,V> response = new MapMessage<>();
		// 	MapMessage<K,V> request = MapMessage.fromBytes(command);
		// 	MapRequestType cmd = request.getType();

		// 	switch (cmd) {
		// 		//read operations on the map
		// 		case GET:
		// 			V ret = replicaMap.get(request.getKey());

		// 			if (ret != null) {
		// 				response.setValue(ret);
		// 			}
		// 			return MapMessage.toBytes(response);
		// 		case SIZE:
		// 			int size = replicaMap.size();
		// 			response.setSize(size);
		// 			return MapMessage.toBytes(response);
		// 		case KEYSET:
		// 			response.setKeySet(replicaMap.keySet());
		// 			return MapMessage.toBytes(response);
		// 	}
		// } catch (IOException | ClassNotFoundException ex) {
		// 	logger.log(Level.SEVERE, "Failed to process unordered request", ex);
		// 	return new byte[0];
		// }
		// return new byte[0];
		return null;
	}

}