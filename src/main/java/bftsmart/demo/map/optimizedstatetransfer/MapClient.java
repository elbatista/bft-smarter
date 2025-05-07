package bftsmart.demo.map.optimizedstatetransfer;

import java.io.IOException;
import bftsmart.demo.map.MapMessage;
import bftsmart.demo.map.MapRequestType;
import bftsmart.tom.ServiceProxy;

public class MapClient {
	
	ServiceProxy serviceProxy;
	
	public MapClient(int clientId) {
		serviceProxy = new ServiceProxy(clientId);
	}

	public void put(int key, byte [] value) {
		try {
			MapMessage<Integer, byte[]> request = new MapMessage<>();
			request.setType(MapRequestType.PUT);
			request.setKey(key);
			request.setValue(value);

			//invokes BFT-SMaRt
			serviceProxy.invokeOrdered(MapMessage.toBytes(request));
		} catch (IOException e) {
			System.out.println("Failed to send PUT request: " + e.getMessage());
		}
	}

	public byte [] get(int key) {
		byte[] rep;
		try {
			MapMessage<Integer, byte[]> request = new MapMessage<>();
			request.setType(MapRequestType.GET);
			request.setKey(key);

			//invokes BFT-SMaRt
			rep = serviceProxy.invokeOrdered(MapMessage.toBytes(request));
		} catch (IOException e) {
			System.out.println("Failed to send GET request: " + e.getMessage());
			return null;
		}

		if (rep.length == 0) {
			return null;
		}
		try {
			MapMessage<Integer, byte[]> response = MapMessage.fromBytes(rep);
			return response.getValue();
		} catch (ClassNotFoundException | IOException ex) {
			System.out.println("Failed to deserialized response of GET request: " + ex.getMessage());
			return null;
		}
	}

	public void remove(int key) {
		try {
			MapMessage<Integer, byte[]> request = new MapMessage<>();
			request.setType(MapRequestType.REMOVE);
			request.setKey(key);

			//invokes BFT-SMaRt
			serviceProxy.invokeOrdered(MapMessage.toBytes(request));
		} catch (IOException e) {
			System.out.println("Failed to send REMOVE request: " + e.getMessage());
		}
	}

	public int size() {
		byte[] rep;
		try {
			MapMessage<Integer, byte[]> request = new MapMessage<>();
			request.setType(MapRequestType.SIZE);

			rep = serviceProxy.invokeOrdered(MapMessage.toBytes(request));
		} catch (IOException e) {
			System.out.println("Failed to send SIZE request " + e.getMessage());
			return -1;
		}
		if (rep.length == 0) {
			return -1;
		}

		try  {
			MapMessage<Integer, byte[]> response = MapMessage.fromBytes(rep);
			return response.getSize();
		} catch (IOException | ClassNotFoundException ex) {
			System.out.println("Failed to deserialized response of SIZE request: " + ex.getMessage());
			return -1;
		}
	}

	public void close() {
		serviceProxy.close();
	}


	public static void main(String[] args) {
		if(args.length < 2) {
			System.out.println("Usage: demo.map.optimizedstatetransfer.MapClient <client id> <#inserts>");
			System.exit(0);
		}

		int clientId = Integer.parseInt(args[0]);
		int numInserts = Integer.parseInt(args[1]);
		MapClient map = new MapClient(clientId);

		long startTime = System.currentTimeMillis();
		for (int i = 0; i < numInserts; i++) {
			map.put(i, ("value" + i).getBytes());
		}
		long endTime = System.currentTimeMillis();
		System.out.println("Insertion time: " + (endTime - startTime) + " ms");
		System.out.println("Map size: " + map.size());

		map.close();

	}

}