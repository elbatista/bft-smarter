package bftsmart.demo.map.optimizedstatetransfer;

import java.io.IOException;
import java.util.Random;
import java.util.stream.IntStream;
// import org.apache.commons.lang3.RandomStringUtils;
import bftsmart.demo.map.MapMessage;
import bftsmart.demo.map.MapRequestType;
import bftsmart.tom.ServiceProxy;

public class MapClient {
	
	ServiceProxy serviceProxy;
	private int valSize, numOp, clientId, skiplistSize;

	public MapClient(int clientId, int numOp, int valSize, int skiplistSize) {
		serviceProxy = new ServiceProxy(clientId);
		this.valSize = valSize;
		this.numOp = numOp;
		this.clientId = clientId;
		this.skiplistSize = skiplistSize;
		start();
	}

	private void start(){
		Random rand = new Random();
		IntStream ints = rand.ints(numOp, 0, skiplistSize);
		PerformanceMetrics metrics = new PerformanceMetrics(valSize, clientId);

		long startTime = System.currentTimeMillis();
		ints.forEach( i -> {
			// 50% get
			// 30% insert
			// 10% delete
			// 10% size
			// int perc = rand.nextInt(100); 

			long latIni = System.currentTimeMillis();
			// if (perc < 80) { // 50%
				get(i);
				// System.out.println("Get on "+i);
			// }
			// else if (perc < 80) { // 30%
			// 	put(i, generateRandValue(rand));
			// } 
			// else if (perc < 90) { // 10%
			// 	remove(i);
			// } 
			// else { // 10%
				// put(i, generateRandValue());
				// put(i, (i+"").getBytes());
				// System.out.println("Put on "+i);

			// }
			metrics.storeLatency(System.currentTimeMillis() - latIni);
			metrics.storeTP();
		});

		long endTime = System.currentTimeMillis();
		metrics.writeLatenciesToFile();
		metrics.writeTPToFile();
		System.out.println("Total time: " + (endTime - startTime) + " ms");
		System.out.println("Avg latency: " + metrics.getAvgLatency());
		System.out.println("MapSize: " + size());
		close();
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

    // private byte[] generateRandValue() {

	// 	return RandomStringUtils.randomAscii(valSize).getBytes();
    //     // byte[] value = new byte[valSize];
    //     // rand.nextBytes(value);
    //     // return value;
    // }

	public static void main(String[] args) {
		if(args.length < 2) {
			System.out.println("Usage: demo.map.optimizedstatetransfer.MapClient <client id> <#operations>");
			System.exit(0);
		}
		int clientId = Integer.parseInt(args[0]);
		int numOp = Integer.parseInt(args[1]);
		int valsize = Integer.parseInt(args[2]);
		int skiplistSize = Integer.parseInt(args[3]);
		new MapClient(clientId, numOp, valsize, skiplistSize);
	}

}