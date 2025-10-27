package bftsmart.demo.map.optimizedstatetransfer;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Random;
import java.util.stream.IntStream;
import bftsmart.demo.map.MapMessage;
import bftsmart.demo.map.MapRequestType;
import bftsmart.tom.ServiceProxy;
import bftsmart.tom.util.Storage;

public class MapClient {
	
	ServiceProxy serviceProxy;
	private int valSize, numOp, clientId, skiplistSize, myId;
	Random rand = new Random();
	private String wload;

	public MapClient(int clientId, int numOp, int valSize, int skiplistSize, boolean populate, int totalCli, String wload) {
		serviceProxy = new ServiceProxy(clientId);
		this.myId = clientId;
		this.valSize = valSize;
		this.numOp = numOp;
		this.clientId = clientId;
		this.skiplistSize = skiplistSize;
		this.wload = wload;
		if(populate)
			populate(totalCli);
		else
			start();
	}

	private int[] calculateKeyRange(int totalKeys, int processId, int totalProcesses) {
        int baseSize = totalKeys / totalProcesses;
        int remainder = totalKeys % totalProcesses;

        int start = processId * baseSize + Math.min(processId, remainder);
        int end = start + baseSize + (processId < remainder ? 1 : 0);

        return new int[]{start, end};
    }

	private void populate(int totalCli){
		int[] range = calculateKeyRange(skiplistSize, myId-1000 , totalCli);
        System.out.println("Process " + myId + " inserts range " + range[0] + " to " + (range[1]-1));


		long startTime = System.currentTimeMillis();
		for(int i = range[0]; i <= (range[1]-1); i++){
			put(i, Storage.generateRandValue(rand, valSize));
		}
		int size = size();
		close();
		System.out.println("Total time to populate state on servers: " + (System.currentTimeMillis() - startTime) + " ms");
		System.out.println("MapSize: " + size + " elements of size " + valSize + "bytes (" +  Storage.convertBytes(((long)size)*valSize) + ")");
	}

	private void start(){
		IntStream ints = rand.ints(numOp, 0, (skiplistSize==0 ? numOp : skiplistSize));
		PerformanceMetrics metrics = new PerformanceMetrics(valSize, clientId);
		
		waitForAllClientsInit();

		System.out.println("Starting: " + LocalDateTime.now());
		long startTime = System.currentTimeMillis();
		ints.forEach( i -> {
			long latIni = System.currentTimeMillis();
			int chance = rand.nextInt(100); // 0 a 99

			int chanceVal = 80;
			
			if(wload.equals("update-heavy")){
				chanceVal = 50;
			}

			if (chance < chanceVal) 
				get(i);
			else
				put(i, Storage.generateRandValue(rand, valSize));

			metrics.storeLatency(System.currentTimeMillis() - latIni);
			metrics.storeTP();
		});

		long endTime = System.currentTimeMillis();
		// metrics.writeLatenciesToFile();
		metrics.stop();
		// metrics.writeTPToFile();
		System.out.println("Total time: " + (endTime - startTime) + " ms");
		// System.out.println("Avg latency: " + metrics.getAvgLatency());
		System.out.println("MapSize: " + size());
		close();
	}

	private void waitForAllClientsInit() {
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

		if (rep == null || rep.length == 0) {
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
		boolean populate = Boolean.valueOf(args[4]);
		int totalCli = Integer.parseInt(args[5]);
		String wload = args[6];

		new MapClient(clientId, numOp, valsize, skiplistSize, populate, totalCli, wload);
	}

}