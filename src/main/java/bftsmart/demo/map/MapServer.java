package bftsmart.demo.map;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectInputStream;
import java.io.ObjectOutput;
import java.io.ObjectOutputStream;
import java.io.PrintWriter;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import bftsmart.tom.MessageContext;
import bftsmart.tom.ServiceReplica;
import bftsmart.tom.server.defaultservices.DefaultSingleRecoverableSocket;
import bftsmart.tom.util.Storage;

public class MapServer extends DefaultSingleRecoverableSocket {

	private Map<Integer, byte[]> replicaMap;
	private Logger logger;
	private int valueSize, mapSize;
	private boolean populateState;
	private int myId;

	public MapServer(int id, int valueSize, int mapSize, boolean populateState) {
		replicaMap = new TreeMap<>();
		logger = Logger.getLogger(MapServer.class.getName());
		this.valueSize = valueSize;
		this.mapSize = mapSize;
		this.populateState = populateState;
		this.myId = id;
		new ServiceReplica(id, this, this);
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
			Boolean.parseBoolean(args[3])
		);
	}

	@Override
	public byte[] appExecuteOrdered(byte[] command, MessageContext msgCtx) {
		try {
			MapMessage<Integer, byte[]> response = new MapMessage<>();
			MapMessage<Integer, byte[]> request = MapMessage.fromBytes(command);
			MapRequestType cmd = request.getType();


			switch (cmd) {
				//write operations on the map
				case PUT:
					byte[] oldValue = replicaMap.put(request.getKey(), request.getValue());

					if (oldValue != null) {
						response.setValue(oldValue);
					}
					return MapMessage.toBytes(response);
				case REMOVE:

					byte[] value = replicaMap.remove(request.getKey());

					if (value != null) {
						response.setValue(value);
						return MapMessage.toBytes(response);
					}
					break;
				case GET:
					byte[] ret = replicaMap.get(request.getKey());

					if (ret != null) {
						response.setValue(ret);
					}
					return MapMessage.toBytes(response);
				case SIZE:
					int size = replicaMap.size();
					response.setSize(size);
					return MapMessage.toBytes(response);
				case KEYSET:
					response.setKeySet(replicaMap.keySet());
					return MapMessage.toBytes(response);
			}
		} catch (IOException | ClassNotFoundException ex) {
			logger.log(Level.SEVERE,"Failed to process ordered request", ex);
			return new byte[0];
		}
		return new byte[0];
	}

	@Override
	public byte[] appExecuteUnordered(byte[] command, MessageContext msgCtx) {
		try {
			MapMessage<Integer, byte[]> response = new MapMessage<>();
			MapMessage<Integer, byte[]> request = MapMessage.fromBytes(command);
			MapRequestType cmd = request.getType();

			switch (cmd) {
				//read operations on the map
				case GET:
					byte[] ret = replicaMap.get(request.getKey());

					if (ret != null) {
						response.setValue(ret);
					}
					return MapMessage.toBytes(response);
				case SIZE:
					int size = replicaMap.size();
					response.setSize(size);
					return MapMessage.toBytes(response);
				case KEYSET:
					response.setKeySet(replicaMap.keySet());
					return MapMessage.toBytes(response);
			}
		} catch (IOException | ClassNotFoundException ex) {
			logger.log(Level.SEVERE, "Failed to process unordered request", ex);
			return new byte[0];
		}
		return new byte[0];
	}

	@Override
	public byte[] getSnapshot() {
		try (ByteArrayOutputStream byteOut = new ByteArrayOutputStream();
				ObjectOutput objOut = new ObjectOutputStream(byteOut)) {
		
			if(getConfig().getByantineReplica() == myId && replicaMap.size()>0){
				int key = 0;
				Random r = new Random();
				key = r.nextInt(replicaMap.size()-1);
				replicaMap.put(key, "Byzantine value".getBytes());
				logger.info("Byzantine replica just corrupted value on a snapshot for key "+ key);
			}
		
			objOut.writeObject(replicaMap);
			return byteOut.toByteArray();
		} catch (IOException e) {
			logger.log(Level.SEVERE, "Error while taking snapshot", e);
		}
		return new byte[0];
	}

	@SuppressWarnings("unchecked")
	@Override
	public void installSnapshot(byte[] state) {
		try (ByteArrayInputStream byteIn = new ByteArrayInputStream(state);
				ObjectInput objIn = new ObjectInputStream(byteIn)) {
			replicaMap = (Map<Integer, byte[]>)objIn.readObject();
		} catch (IOException | ClassNotFoundException e) {
			logger.log(Level.SEVERE, "Error while installing snapshot", e);
		}
	}

	public void initReplicaState(){
		if(!populateState) return;

        Random rand = new Random(getConfig().getSVCSkipListSeed());

        System.out.println("Populating replica state (Tree Map)");

        long ini = System.currentTimeMillis();
        for (int i = 0; i < mapSize; i++){
            replicaMap.put(i, Storage.generateRandValue(rand, valueSize));
        }

        System.out.println("Done populating replica state. Took " + (System.currentTimeMillis() - ini) );
        System.out.println("There are " + replicaMap.size() + " elements of " + valueSize + " bytes each");
        System.out.println("Total Size: " + Storage.convertBytes(replicaMap.size() * valueSize));

        try {
            PrintWriter printerOut = new PrintWriter("/home/elia/bft-smarter/files/InitStateRep"+getSVController().getStaticConf().getProcessId());
            printerOut.println("State size: " + replicaMap.size());
            printerOut.flush();
            printerOut.close();
        } catch (Exception ex) {
            ex.printStackTrace();
        }
	}

}