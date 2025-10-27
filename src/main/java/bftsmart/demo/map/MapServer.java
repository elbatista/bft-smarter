package bftsmart.demo.map;

import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectInputStream;
import java.io.ObjectOutput;
import java.io.ObjectOutputStream;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.OperatingSystemMXBean;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import bftsmart.demo.map.optimizedstatetransfer.PerformanceMetrics;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.basic.Node;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.SVCSkipList;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated.SVNode;
import bftsmart.tom.MessageContext;
import bftsmart.tom.ServiceReplica;
import bftsmart.tom.server.defaultservices.DefaultSingleRecoverableSocket;
import bftsmart.tom.util.Storage;

public class MapServer extends DefaultSingleRecoverableSocket {

	private SVCSkipList replicaState;
	private int valueSize, mapSize;
	private boolean populateState;
	private int myId;
	private final Logger logger = LoggerFactory.getLogger(this.getClass());
	private PerformanceMetrics metrics;
	private static final long LOG_INTERVAL_MS = 1000;

	public MapServer(int id, int valueSize, int mapSize, boolean populateState, boolean sys_usage_monitor) {
		
		this.valueSize = valueSize;
		this.mapSize = mapSize;
		this.populateState = populateState;
		this.myId = id;
		metrics = new PerformanceMetrics(valueSize, id, true);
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
			System.out.println("Usage: demo.map.MapServer <server id>");
			System.exit(-1);
		}
		new MapServer(
			Integer.parseInt(args[0]),
			Integer.parseInt(args[1]), 
			Integer.parseInt(args[2]),
			Boolean.parseBoolean(args[3]),
			Boolean.parseBoolean(args[5])
		);
	}

	@Override
	public byte[] appExecuteOrdered(byte[] command, MessageContext msgCtx) {
		try {
			MapMessage<Integer, byte[]> response = new MapMessage<>();
			MapMessage<Integer, byte[]> request = MapMessage.fromBytes(command);
			MapRequestType cmd = request.getType();

			if(mapSize == 0) return MapMessage.toBytes(response);

			switch (cmd) {
				//write operations on the map
				case PUT:
					replicaState.insert(request.getKey(), request.getValue());
					response.setValue(request.getValue());
					return MapMessage.toBytes(response);
				case REMOVE:
					replicaState.logicalDelete(request.getKey());
					return MapMessage.toBytes(response);
				case GET:
					byte[] ret = replicaState.find(request.getKey());
					if (ret != null) {
						response.setValue(ret);
					}
					return MapMessage.toBytes(response);
				case SIZE:
					int size = replicaState.size();
					response.setSize(size);
					return MapMessage.toBytes(response);
				
			}
		} catch (IOException | ClassNotFoundException ex) {
			logger.info("Failed to process ordered request", ex);
			return new byte[0];
		}
		finally{
			metrics.storeTP();
		}
		return new byte[0];
	}

	@Override
	public byte[] appExecuteUnordered(byte[] command, MessageContext msgCtx) {
		logger.error("appExecuteUnordered not supported");
		return null;
	}

	@Override
	public List<byte[]> getSnapshot() {

		if(replicaState == null){
			replicaState = new SVCSkipList(
				getConfig().getSVCSkipListProb(), 
				getConfig().getSVCSkipListSeed(), 1
			);
		}

		List<byte[]> list = new ArrayList<>();
		try{

			if(getConfig().getByantineReplica() == myId && replicaState.size()>0){
				int key = 0;
				Random r = new Random();
				key = r.nextInt(replicaState.size()-1);
				replicaState.insert(key, "Byzantine value".getBytes());
				logger.info("Byzantine replica just corrupted value on a snapshot for key "+ key);
			}

			serializeState(list);
		
			// objOut.writeObject(replicaMap);
			// return byteOut.toByteArray();

			return list;
		} catch (IOException e) {
			logger.error( "Error while taking snapshot");
		}
		return null;
	}

	private void serializeState(List<byte[]> list) throws IOException {

		logger.info("Serializing Skiplist");
		
		SVNode curr = replicaState.getHead();
		int version = replicaState.getCurrentVersion();
		int count = 0;

		while(curr.getDown(version) != null) curr = curr.getDown(version);

		// curr = curr.getDown(version);
		// logger.info("Found bottom head");

		while (curr != null){
			ByteArrayOutputStream byteOut = new ByteArrayOutputStream();
			ObjectOutput objOut = new ObjectOutputStream(byteOut);

			// logger.info("Created new OOS");


			if((count + 1000000) > replicaState.size())
				objOut.writeInt(replicaState.size() - count);
			else 
				objOut.writeInt(1000000);

			while(curr != null){

				// logger.info("Current node is " + curr.toString());

				objOut.writeInt(curr.getKey());
				objOut.writeShort(curr.getHeight(version));
				objOut.writeBoolean(curr.isDeleted());
				if(curr.getValue() != null && curr.getValue().length > 0){
					objOut.writeInt(curr.getValue().length);
					objOut.write(curr.getValue());
				}
				else{
					objOut.writeInt(0);
				}

				curr = curr.getRight(version);
				count++;
				if(count % 1000000 == 0) break;

			}

			objOut.flush();
			byteOut.flush();
			if (byteOut.size() > 0){
				list.add(byteOut.toByteArray());
			}
			objOut.close();
			byteOut.close();
		}

		logger.info("Serialization resulted in a List of size {}", list.size());


	}

	@SuppressWarnings("unchecked")
	@Override
	public void installSnapshot(List<byte[]> state) {
		// try (ByteArrayInputStream byteIn = new ByteArrayInputStream(state);
		// 		ObjectInput objIn = new ObjectInputStream(byteIn)) {
		// 	replicaMap = (Map<Integer, byte[]>)objIn.readObject();
		// } catch (IOException | ClassNotFoundException e) {
		// 	logger.log(Level.SEVERE, "Error while installing snapshot", e);
		// }

		replicaState = new SVCSkipList(
			getConfig().getSVCSkipListProb(), 
			getConfig().getSVCSkipListSeed(), 1
		);

		try {
			for(byte[] bytes : state){
				ByteArrayInputStream byteIn = new ByteArrayInputStream(bytes);
				ObjectInput objIn = new ObjectInputStream(byteIn);
				int numNodes = objIn.readInt();
				for (int j = 0; j < numNodes; j++) {
					int key = objIn.readInt();
                    short height = objIn.readShort();
                    boolean deleted = objIn.readBoolean();
                    byte [] value = null;
                    int valueLength = objIn.readInt();
                    if(valueLength > 0){
                        value = new byte[valueLength];
                        objIn.readFully(value);
                    }
					if(key != Node.negInf && key != Node.posInf){
						replicaState.insert(key, value);
						if(deleted){
							replicaState.logicalDelete(key);
						}
					}
				}
			}
		}
		catch(IOException e){
			logger.error( "Error while installing snapshot", e);
		}
	}

	public void initReplicaState(){

		if(!populateState) return;

        Random rand = new Random(getConfig().getSVCSkipListSeed());

        logger.info("Populating replica state (SkipList single version)");

        long ini = System.currentTimeMillis();
        for (int i = 0; i < mapSize; i++){
            replicaState.insert(i, Storage.generateRandValue(rand, valueSize));
        }

        logger.info("Done populating replica state. Took " + (System.currentTimeMillis() - ini) );
        logger.info("There are " + replicaState.size() + " elements of " + valueSize + " bytes each");
        logger.info("Total Size: " + Storage.convertBytes(((long)replicaState.size()) * valueSize));
        logger.info("Curr Version: " + replicaState.getCurrentVersion());
        logger.info("Skiplist height: " + replicaState.getHeight());

        try {
            PrintWriter printerOut = new PrintWriter("/home/elia/bft-smarter/files/InitStateRep"+getSVController().getStaticConf().getProcessId());
            printerOut.println("State size: " + replicaState.size());
            printerOut.flush();
            printerOut.close();
        } catch (Exception ex) {
            ex.printStackTrace();
        }
	}

}