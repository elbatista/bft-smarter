package bftsmart.demo.map.optimizedstatetransfer;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import bftsmart.demo.map.MapMessage;
import bftsmart.demo.map.MapRequestType;
import bftsmart.tom.MessageContext;
import bftsmart.tom.ServiceReplica;
import bftsmart.tom.server.optimizedstatetransfer.OSTSingleRecoverable;

public class MapServer extends OSTSingleRecoverable {

	private Logger logger;
	
	public MapServer(int id, int valueSize, int skiplistSize, boolean populateState, int cl) {
		super(valueSize, skiplistSize, populateState, cl);
		logger = Logger.getLogger(MapServer.class.getName());
		new ServiceReplica(id, this, this);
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
			Integer.parseInt(args[4])
		);
	}

	@Override
	public byte[] appExecuteOrdered(byte[] command, MessageContext msgCtx) {
		try {
			MapMessage<Integer, byte[]> response = new MapMessage<>();
			MapMessage<Integer, byte[]> request = MapMessage.fromBytes(command);
			MapRequestType cmd = request.getType();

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