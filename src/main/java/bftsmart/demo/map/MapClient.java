package bftsmart.demo.map;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.IntStream;
import bftsmart.demo.map.optimizedstatetransfer.PerformanceMetrics;
import bftsmart.tom.ServiceProxy;
import bftsmart.tom.util.Storage;

public class MapClient<K, V> implements Map<K, V>{
	
	ServiceProxy serviceProxy;
	
	public MapClient(int clientId) {
		serviceProxy = new ServiceProxy(clientId);
	}

	@Override
	public V put(K key, V value) {
		byte[] rep;
		try {
			MapMessage<K,V> request = new MapMessage<>();
			request.setType(MapRequestType.PUT);
			request.setKey(key);
			request.setValue(value);

			//invokes BFT-SMaRt
			rep = serviceProxy.invokeOrdered(MapMessage.toBytes(request));
		} catch (IOException e) {
			System.out.println("Failed to send PUT request: " + e.getMessage());
			return null;
		}
		if (rep.length == 0) {
			return null;
		}

		try {
			MapMessage<K,V> response = MapMessage.fromBytes(rep);
			return response.getValue();
		} catch (ClassNotFoundException | IOException ex) {
			System.out.println("Failed to deserialized response of PUT request: " + ex.getMessage());
			return null;
		}
	}

	@Override
	public V get(Object key) {
		byte[] rep;
		try {
			MapMessage<K,V> request = new MapMessage<>();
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
			MapMessage<K,V> response = MapMessage.fromBytes(rep);
			return response.getValue();
		} catch (ClassNotFoundException | IOException ex) {
			System.out.println("Failed to deserialized response of GET request: " + ex.getMessage());
			return null;
		}
	}

	@Override
	public V remove(Object key) {
		byte[] rep;
		try {
			MapMessage<K,V> request = new MapMessage<>();
			request.setType(MapRequestType.REMOVE);
			request.setKey(key);

			//invokes BFT-SMaRt
			rep = serviceProxy.invokeOrdered(MapMessage.toBytes(request));
		} catch (IOException e) {
			System.out.println("Failed to send REMOVE request: " + e.getMessage());
			return null;
		}
		if (rep.length == 0) {
			return null;
		}

		try {
			MapMessage<K,V> response = MapMessage.fromBytes(rep);
			return  response.getValue();
		} catch (ClassNotFoundException | IOException ex) {
			System.out.println("Failed to deserialized response of PUT request: " + ex.getMessage());
			return null;
		}
	}

	@Override
	public int size() {
		byte[] rep;
		try {
			MapMessage<K,V> request = new MapMessage<>();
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
			MapMessage<K,V> response = MapMessage.fromBytes(rep);
			return response.getSize();
		} catch (IOException | ClassNotFoundException ex) {
			System.out.println("Failed to deserialized response of SIZE request: " + ex.getMessage());
			return -1;
		}
	}

	@Override
	public Set<K> keySet() {
		byte[] rep;
		try {
			MapMessage<K,V> request = new MapMessage<>();
			request.setType(MapRequestType.KEYSET);

			//invokes BFT-SMaRt
			rep = serviceProxy.invokeOrdered(MapMessage.toBytes(request));
		} catch (IOException e) {
			System.out.println("Failed to send KEYSET request: " + e.getMessage());
			return Collections.emptySet();
		}

		if (rep.length == 0) {
			return Collections.emptySet();
		}
		try {
			MapMessage<K,V> response = MapMessage.fromBytes(rep);
			return response.getKeySet();
		} catch (ClassNotFoundException | IOException ex) {
			System.out.println("Failed to deserialized response of KEYSET request: " + ex.getMessage());
			return Collections.emptySet();
		}
	}
	
	public void close() {
		serviceProxy.close();
	}

	@Override
	public void clear() {
		throw new UnsupportedOperationException("Not supported yet.");
	}

	@Override
	public boolean containsKey(Object key) {
		throw new UnsupportedOperationException("Not supported yet.");
	}

	@Override
	public boolean containsValue(Object value) {
		throw new UnsupportedOperationException("Not supported yet.");
	}

	@Override
	public Set<Entry<K, V>> entrySet() {
		throw new UnsupportedOperationException("Not supported yet.");
	}

	@Override
	public boolean isEmpty() {
		throw new UnsupportedOperationException("Not supported yet.");
	}

	@Override
	public void putAll(Map<? extends K, ? extends V> m) {
		throw new UnsupportedOperationException("Not supported yet.");
	}

	@Override
	public Collection<V> values() {
		throw new UnsupportedOperationException("Not supported yet.");
	}

	public static void main(String[] args) {
		if(args.length < 2) {
			System.out.println("Usage: demo.map.MapClient <client id> <#operations>");
			System.exit(0);
		}
		int clientId = Integer.parseInt(args[0]);
		int numOp = Integer.parseInt(args[1]);
		int valsize = Integer.parseInt(args[2]);
		int mapSize = Integer.parseInt(args[3]);
		String wload = args[6];
		MapClient<Integer, byte[]> map = new MapClient<>(clientId);

		Random rand = new Random();
		IntStream ints = rand.ints(numOp, 0, (mapSize==0 ? numOp: mapSize));
		PerformanceMetrics metrics = new PerformanceMetrics(valsize, clientId);
		int countOp = 0;


		waitForAllClientsInit();
		System.out.println("Starting: " + LocalDateTime.now());
		long startTime = System.currentTimeMillis();

		for(int i : ints.toArray()){
			long latIni = System.currentTimeMillis();
			int chance = rand.nextInt(100); // 0 a 99

			int chanceVal = 80;
			
			if(wload.equals("update-heavy")){
				chanceVal = 50;
			}

			if (chance < chanceVal) 
				map.get(i);
			else
				map.put(i, Storage.generateRandValue(rand, valsize));
				
			metrics.storeLatency(System.currentTimeMillis() - latIni);
			metrics.storeTP();
			countOp++;
			if(countOp % 100 == 0) System.out.println("Executed " + countOp + " operations");
		}

		long endTime = System.currentTimeMillis();
		// metrics.writeLatenciesToFile();
		metrics.stop();
		// metrics.writeTPToFile();
		System.out.println("Total time: " + (endTime - startTime) + " ms");
		// System.out.println("Avg latency: " + metrics.getAvgLatency());
		System.out.println("MapSize: " + map.size());
		map.close();
	}
	
	private static void waitForAllClientsInit() {
        String directoryPath = "/home/elia/bft-smarter/files";
        String targetFileName = "allCliInit";

        File fileToWatch = new File(directoryPath, targetFileName);

        // Loop until the file exists
        while (!fileToWatch.exists()) {
            try {
                Thread.sleep(1);
            } catch (InterruptedException e) {
                System.err.println("Interrupted while waiting for file.");
                Thread.currentThread().interrupt();
                return;
            }
        }
	}

}