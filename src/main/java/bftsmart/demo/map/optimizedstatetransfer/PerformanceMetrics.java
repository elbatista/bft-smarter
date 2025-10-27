package bftsmart.demo.map.optimizedstatetransfer;

import java.io.BufferedWriter;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.LinkedBlockingQueue;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.Cluster;

public class PerformanceMetrics {
    private long startTime;
    private long endTime;
    private int valueSize;
    private ArrayList<Integer> clusterSizes = new ArrayList<>();
    private ArrayList<Long> validationTimes = new ArrayList<>();
    private LinkedBlockingQueue<Long> latencies = new LinkedBlockingQueue<>();
    private Cluster [] clusters;
    private long startTimeHashing;
    private long endTimeHashing;
    private long startTimePopulate;
    private long endTimePopulate;
    private int replicaId;
    private int second = 0;
    private int[] tpPerSecond = new int[5000];
    private Timer timer = new Timer();
    private boolean printTp, stop=false;

    public PerformanceMetrics(int valueSize, int id, boolean printTp) {
        this(valueSize, id);
        this.printTp = printTp;
    }

    public PerformanceMetrics(int valueSize, int id) {
        this.valueSize = valueSize;
        this.replicaId = id;
        if(id > 100) new Thread(new Runnable() {
            @Override
            public void run() {
                String filename = "/home/elia/bft-smarter/files/latCli"+replicaId+".txt";
                try (FileOutputStream fos = new FileOutputStream(filename, true);
                    OutputStreamWriter osw = new OutputStreamWriter(fos);
                    BufferedWriter writer = new BufferedWriter(osw)) {
                    while(!stop){
                        Long latency = latencies.take(); 
                        writer.write(latency.toString());
                        writer.newLine();
                        writer.flush();
                        // Force sync to disk
                        fos.getFD().sync();
                    }
                    writer.close();
                } catch (IOException | InterruptedException e) {
                    System.err.println("Error writing latencies to file: " + e.getMessage());
                }
            }
        }).start();
        timer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                second++;
                if(printTp){
                    System.out.printf("Tp at %s (sec %d): %d\n",
                    java.time.LocalDateTime.now().withNano(0),
                    second - 1,
                    tpPerSecond[second - 1]
                    );
                }
                else {
                    // String[] cmd = {"echo "+tpPerSecond[second - 1], ">>", "/home/elia/bft-smarter/files/tpCli"+replicaId+".txt"};
                    
                    System.out.println("Tp cli at sec " + (second-1) + ": " + tpPerSecond[second - 1]);
                    
                    // ProcessBuilder pb = new ProcessBuilder(cmd);
                    // Process process;
                    // try {
                    //     process = pb.start();
                    //     process.waitFor();
                    // } catch (Exception e) {}
                }
            }
        }, 0, 1000);
    }

    public void setClusters(Cluster[] clusters) {
        this.clusters = clusters;
    }

    public void start() {
        startTime = System.currentTimeMillis();
    }

    public void startHashing() {
        startTimeHashing = System.currentTimeMillis();
    }

    public void endHashing() {
        endTimeHashing = System.currentTimeMillis();
    }

    public long getHashingTime() {
        return endTimeHashing - startTimeHashing;
    }

    public void stop() {
        stop=true;
        endTime = System.currentTimeMillis();
    }

    public long getElapsedTime() {
        return endTime - startTime;
    }

    public void startPopulate() {
        startTimePopulate = System.currentTimeMillis();
    }

    public void endPopulate() {
        endTimePopulate = System.currentTimeMillis();
    }

    public long getPopulateTime() {
        return endTimePopulate - startTimePopulate;
    }

    public void addClusterSize(int size) {
        clusterSizes.add(size);
    }

    public synchronized void addClusterValidationTime(long time) {
        validationTimes.add(time);
    }

    public void storeLatency(Long lat){
        latencies.offer(lat);
    }

    public double getAverageClusterSize() {
        if (clusterSizes.isEmpty()) {
            return 0;
        }
        int totalSize = 0;
        for (int size : clusterSizes) {
            totalSize += size;
        }
        return (double) totalSize / clusterSizes.size();
    }

    private String formatDecimal(double value) {
        return String.format("%.2f", value);
    }

    private String convertBytes(long bytes) {
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int unitIndex = 0;
        double size = bytes;
        while (size >= 1024 && unitIndex < units.length - 1) {
            size /= 1024;
            unitIndex++;
        }
        return String.format("%.2f %s", size, units[unitIndex]);
    }

    public String convertTime(long time) {
        // Duration duration = Duration.ofMillis(time);
        // long ms = duration.toMillis();
        // if(ms < 1000) {
            return time + " ms";
        // }
        // long seconds = duration.getSeconds();
        // long HH = seconds / 3600;
        // long MM = (seconds % 3600) / 60;
        // long SS = seconds % 60;
        // return String.format("%02d:%02d:%02d", HH, MM, SS);
    }

    private double getAvgProofSize() {
        double totalProofSize = 0;
        if(clusters == null) {
            System.out.println("Clusters is null");
            return 0;
        }
        if(clusters.length == 0) {
            System.out.println("Clusters is empty");
            return 0;
        }
        for(Cluster cluster : clusters) {
            totalProofSize += cluster.getProofSize();
        }
        return totalProofSize / clusters.length;
    }

    public double getAvgValidationTimes() {
        if (validationTimes.isEmpty()) {
            return 0;
        }
        long totalTime = 0;
        for (long time : validationTimes) {
            totalTime += time;
        }
        return totalTime / validationTimes.size();
    }

    public void storeTP(){
        tpPerSecond[second]++;
    }

    public void printMetricsClient() {
        System.out.println("\n--------------------------------");
        System.out.println("Performance Metrics:");
        System.out.println("Elapsed Time: " + convertTime(getElapsedTime()));
        System.out.println("Average Cluster Size: " + formatDecimal(getAverageClusterSize()) + " nodes (~" +convertBytes((long)(getAverageClusterSize() * valueSize)) + ")");
        System.out.println("Average Proof Size: " + formatDecimal(getAvgProofSize()) + " elements");
        System.out.println("Average Cluster Validation Time: " + convertTime((long)getAvgValidationTimes()));
        System.out.println("--------------------------------\n");
    }

    public void printMetricsServer() {
        System.out.println("\n--------------------------------");
        System.out.println("Performance Metrics:");
        System.out.println("Populate Time: " + convertTime(getPopulateTime()));
        System.out.println("Hashing Time: " + convertTime(getHashingTime()));
        System.out.println("Total Time to Send My Clusters: " + convertTime(getElapsedTime()));
        System.out.println("--------------------------------\n");
    }

    // public void writeLatenciesToFile() {
    //     String filename = "/home/elia/bft-smarter/files/latCli"+replicaId+".txt";
    //     try (BufferedWriter writer = new BufferedWriter(new FileWriter(filename))) {
    //         for (Long latency : latencies) {
    //             writer.write(latency.toString());
    //             writer.newLine();
    //         }
    //         writer.flush();
    //         writer.close();
    //     } catch (IOException e) {
    //         System.err.println("Error writing latencies to file: " + e.getMessage());
    //     }
    // }
    // public void writeTPToFile() {
    //     timer.cancel();
    //     String filename = "/home/elia/bft-smarter/files/tpCli"+replicaId+".txt";
    //     try (BufferedWriter writer = new BufferedWriter(new FileWriter(filename))) {
    //         for (int tp : tpPerSecond) {
    //             writer.write(String.valueOf(tp));
    //             writer.newLine();
    //         }
    //         writer.flush();
    //         writer.close();
    //     } catch (IOException e) {
    //         System.err.println("Error writing tp to file: " + e.getMessage());
    //     }
    // }

    public double getAvgLatency() {
        if (latencies.isEmpty()) {
            return 0;
        }
        long totalTime = 0;
        for (long time : latencies) {
            totalTime += time;
        }
        return totalTime / latencies.size();
    }
    
}
