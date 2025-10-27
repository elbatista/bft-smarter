package bftsmart.demo.map.optimizedstatetransfer;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Scanner;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PlotResults {

    private int[] tp = new int[10000];
    private int[][] tpServer;
    private int numReplicas = 0;
    private int numClients = 0;
    private int clusterLevel = 0;
    private int seconds = 60;
    private String clFilter, dsFilter, dsSize;
    private int repf = -1;
    private int tpSecInit = 1;
    String baseExpDir = "/home/elia/bft-smarter/expProfiler/";

    private Logger logger = LoggerFactory.getLogger(this.getClass());

    public PlotResults(
        int replicas, int cli, int cl, 
        int vs, String baseline, int seconds, 
        String byz, int byzB, String dss, 
        String clFilter, String dsFilter, int repf, int tpIni, String wload
    ){
        this.numReplicas = replicas;
        this.numClients = cli;
        this.clusterLevel = cl;
        this.seconds = seconds;
        this.clFilter = clFilter;
        this.dsFilter = dsFilter;
        this.dsSize = dss;
        this.repf = repf;
        this.tpSecInit = tpIni;
        this.baseExpDir += wload + "/";

        String directoryPath = baseExpDir + (baseline==""?"":(baseline+"/"));

        if(byz.equals("byz")){
            directoryPath += "byz/behave"+byzB+"/";
        }
        
        directoryPath += numReplicas+"Replicas" + "/ds" + dss +  "/cl"+clusterLevel+"/vs"+vs+"/"+numClients+"-cli/exp#1";
        // readTPFiles(directoryPath);
        // plotTP(directoryPath);
        plotRecoverTime(directoryPath, byzB);
        // plotTPLatPerClients(vs,baseline);
        // printAvgTpServer("/home/elia/bft-smarter/experiments_EU/read-most/4Replicas/ds1gb/cl9/vs1024/1200-cli/exp#1");
        // printAvgTpServer("/home/elia/bft-smarter/experiments_EU/read-most/4Replicas/ds2gb/cl9/vs1024/1200-cli/exp#1");
        // printAvgTpServer("/home/elia/bft-smarter/experiments_EU/read-most/4Replicas/ds4gb/cl9/vs1024/1200-cli/exp#1");
        // printAvgTpServer("/home/elia/bft-smarter/experiments_EU/read-most/baseline/4Replicas/ds1gb/cl9/vs1024/1200-cli/exp#1");
        // printAvgTpServer("/home/elia/bft-smarter/experiments_EU/read-most/baseline/4Replicas/ds2gb/cl9/vs1024/1200-cli/exp#1");
        // printAvgTpServer("/home/elia/bft-smarter/experiments_EU/read-most/baseline/4Replicas/ds4gb/cl9/vs1024/1200-cli/exp#1");


        // printAvgTpServer("/home/elia/bft-smarter/experiments_EU/read-most/baseline/4Replicas/ds2gb/cl9/vs1024/1200-cli/exp#1");
        // printAvgTpCli("/home/elia/bft-smarter/experiments_EU/read-most/baseline/4Replicas/ds2gb/cl9/vs1024/1200-cli/exp#1");

    }

    private void printAvgTpCli(String directoryPath) {
        File dir = new File(directoryPath+"/logs/clients");
        if (!dir.exists() || !dir.isDirectory()) {
            System.out.println("Invalid directory: " + directoryPath);
        }

        ArrayList<Integer>[] values = new ArrayList[1200];
        for (File file : dir.listFiles()) {
            if (file.isFile() && file.getName().startsWith("client")) {
                int cli = Integer.valueOf(file.getName().replace("client", "").replace(".txt", "")) - 1001;
                values[cli] = new ArrayList<>();
                try (Scanner scanner = new Scanner(file)) {
                    while (scanner.hasNextLine() ) {
                        String line = scanner.nextLine();
                        if(line.startsWith("Tp cli at")){
                            int tpValue = Integer.valueOf(line.split(":")[1].trim());
                            values[cli].add(tpValue);
                        }
                    }
                } catch (FileNotFoundException e) {}
            }
        }

        double totalSum = 0;
        int totalCount = 0;

        for(List<Integer> l : values){
            // Remove zeros do ini e fim
            while(l.get(0) == 0) l.remove(0);
            while (!l.isEmpty() && l.get(l.size() - 1) == 0) l.remove(l.size() - 1);
            int size = l.size();
            // Cortar 10% do início
            int cutStart = (int) (size * 0.1);
            if (cutStart > 0 && size > cutStart) {
                l.subList(0, cutStart).clear();
            }

            // Atualiza size após cortar início
            size = l.size();
            // Cortar 10% do fim
            int cutEnd = (int) (size * 0.1);
            if (cutEnd > 0 && size > cutEnd) {
                l.subList(size - cutEnd, size).clear();
            }
            for(int i : l){
                totalSum+=i;
                totalCount++;
            }
        }
        double overallAvg = totalCount == 0 ? 0 : totalSum / totalCount;
        System.out.println(directoryPath + " : " + overallAvg*1200);

    }
    
    private void printAvgTpServer(String directoryPath) {
        File dir = new File(directoryPath+"/logs");
        if (!dir.exists() || !dir.isDirectory()) {
            System.out.println("Invalid directory: " + directoryPath);
        }
        ArrayList<Integer>[] values = new ArrayList[4];
        for (File file : dir.listFiles()) {
            if (file.isFile() && file.getName().startsWith("replica")) {
                int replica = Integer.valueOf(file.getName().replace("replica", "").replace(".txt", ""));
                values[replica] = new ArrayList<>();
                try (Scanner scanner = new Scanner(file)) {
                    while (scanner.hasNextLine() ) {
                        String line = scanner.nextLine();
                        if(line.startsWith("Tp at")){
                            Pattern pattern = Pattern.compile(".*:\\s*(\\d+)$");
                            Matcher matcher = pattern.matcher(line);
                            if (matcher.find()) {
                                int tpValue = Integer.valueOf(matcher.group(1).trim());
                                values[replica].add(tpValue);
                            }
                        }
                    }
                } catch (FileNotFoundException e) {}
            }
        }

        int i = 0;
        double totalSum = 0;
        int totalCount = 0;
        
        for(List<Integer> l : values){
            // Remove zeros do ini e fim
            while(l.get(0) == 0) l.remove(0);
            while (!l.isEmpty() && l.get(l.size() - 1) == 0) l.remove(l.size() - 1);
            
            int size = l.size();
            // Cortar 10% do início
            int cutStart = (int) (size * 0.1);
            if (cutStart > 0 && size > cutStart) {
                l.subList(0, cutStart).clear();
            }

            // Atualiza size após cortar início
            size = l.size();
            // Cortar 10% do fim
            int cutEnd = (int) (size * 0.1);
            if (cutEnd > 0 && size > cutEnd) {
                l.subList(size - cutEnd, size).clear();
            }

            // Calcular média da lista resultante
            double sum = 0;
            for (int v : l) {
                sum += v;
            }
            double avg = l.isEmpty() ? 0 : sum / l.size();
            // System.out.println(i + " : " + avg);

            // Atualizar soma e contagem total para média geral
            totalSum += sum;
            totalCount += l.size();
            i++;
        }
        double overallAvg = totalCount == 0 ? 0 : totalSum / totalCount;
        System.out.println(directoryPath + " : " + overallAvg);
        
        

    }

    private void plotTPLatPerClients(int vs, String baseline) {
        int[] clis = new int[]{
            200
            ,400
            ,600
            ,800
            ,1000
            ,1200
            ,1400
            ,1600
            ,1800
            ,2000
            // 2200,2400,2600
        };
        
        String directoryPath = baseExpDir+numReplicas+"Replicas/ds"+dsSize+"/cl"+clusterLevel+"/vs"+vs+"/";//+numClients+"-cli/exp#1";
        String directoryPathBase = baseExpDir+"baseline/"+numReplicas+"Replicas/ds"+dsSize+"/cl"+clusterLevel+"/vs"+vs+"/";//+numClients+"-cli/exp#1";
        for(int cli : clis){
            // media de cada tp file, e somo todos
            double avgTp = calcAvgTP(directoryPath + cli + "-cli/exp#1");
            double avgLat = calcAvgLat(directoryPath + cli + "-cli/exp#1");
            double avgTpBase = calcAvgTP(directoryPathBase + cli + "-cli/exp#1");
            double avgLatBase = calcAvgLat(directoryPathBase + cli + "-cli/exp#1");
            System.out.println(cli + " " + avgTp + " " + avgTpBase + " " + avgLat + " " + avgLatBase);
        }
    }

    private double calcAvgLat(String directoryPath) {
        File dir = new File(directoryPath + "/files");
        if (!dir.exists() || !dir.isDirectory()) {
            System.out.println("Invalid directory: " + directoryPath);
            return 0;
        }

        ArrayList<Integer> values = new ArrayList<>();
        for (File file : dir.listFiles()) {
            if (file.isFile() && file.getName().startsWith("latCli")) {
                try (Scanner scanner = new Scanner(file)) {
                    while (scanner.hasNextLine()) {
                        String line = scanner.nextLine().trim();
                        values.add(Integer.valueOf(line));
                    }
                } catch (FileNotFoundException e) {
                    // handle or log as needed
                }
            }
        }

        // if (values.size() == 0) return 0;

        // // // Sort values if you want to discard by sorted order (trim outliers)
        // // // Collections.sort(values);

        // // Or if you want to discard by position (first 10% and last 10% of sequence)
        // int n = values.size();
        // int discardCount = (int)(n * 0.05);

        // // Defensive checks
        // if (n < 10) {
        //     // Too little data, return average as-is
        //     return avg(values);
        // }

        // List<Integer> trimmed = values.subList(discardCount, n - discardCount);

        return avg(values);
    }

    private double calcAvgTP(String directoryPath) {
        File dir = new File(directoryPath+"/files");
        if (!dir.exists() || !dir.isDirectory()) {
            System.out.println("Invalid directory: " + directoryPath);
            return 0;
        }
        double sum = 0;
        ArrayList<Integer> values = new ArrayList<>();
        for (File file : dir.listFiles()) {
            if (file.isFile() && file.getName().startsWith("tpCli")) {
                values.clear();
                try (Scanner scanner = new Scanner(file)) {
                    // int second = 1;
                    while (scanner.hasNextLine() ) {//&& second <=60
                        String line = scanner.nextLine().trim();
                        if(Integer.valueOf(line) > 0 )
                            values.add(Integer.valueOf(line));
                        // second++;
                    }
                } catch (FileNotFoundException e) {}

                // Sort values if you want to discard by sorted order (trim outliers)
                // Collections.sort(values);

                // // Or if you want to discard by position (first 10% and last 10% of sequence)
                // int n = values.size();
                // int discardCount = (int)(n * 0.05);

                // // Defensive checks
                // if (n < 10) {
                //     // Too little data, return average as-is
                //     return avg(values);
                // }

                // List<Integer> trimmed = values.subList(discardCount, n - discardCount);
                // System.out.println(values);

                sum += avg(values);
            }
        }
        return sum;
    }

    private double avg(List<Integer> values) {
        int sum = 0;
        if (values == null || values.isEmpty()) return 0;
        for (int i : values) sum += i;
        return sum / values.size();
    }

    private double avgDbl(ArrayList<Double> values) {
        double sum = 0;
        if (values == null || values.isEmpty()) return 0;
        for (double i : values) sum += i;
        return sum / values.size();
    }

    private void plotTP(String directoryPath) {
        try {

            File file = new File(directoryPath+"/plots/tp/data.dat");
            File parentDir = file.getParentFile();
            if (parentDir != null && !parentDir.exists()) {
                parentDir.mkdirs();
            }

            PrintWriter writer = new PrintWriter(file);
            int second = 1;
            for (int value : tp) {
                if(value > 0){
                    writer.println(second + " "+ value);
                    second++;
                }
            }
            writer.flush();
            writer.close();

            PrintWriter printerOut = new PrintWriter(directoryPath+"/plots/tp/plot.p");
            printerOut.println( "set terminal pdf dashed size 5, 2.5 font \",14\" ");
            printerOut.println( "set key right top maxrow 2 ");
            printerOut.println( "set ylabel \"Throughput (kops)\" ");
            printerOut.println( "set xlabel \"Second\" ");
            printerOut.println( "set grid ytics lt 0 lw 1 ");
            printerOut.println( "set grid xtics lt 0 lw 1 ");
            printerOut.println("set xtics 25 ");
            printerOut.println("set xrange [0:"+seconds+"] ");
            printerOut.println("set yrange [0:30] ");
            printerOut.println( "set output '"+directoryPath+"/plots/tp/tp.pdf' ");
            printerOut.println( "plot '"+directoryPath+"/plots/tp/data.dat' using ($2/1000) notitle with lines ");

            printerOut.flush();
            printerOut.close();

            Process process;
            process = Runtime.getRuntime().exec("gnuplot "+directoryPath+"/plots/tp/plot.p");
            process.waitFor();
        } catch (Exception e) {
            e.printStackTrace();
        } 
    }

    private void plotTPServer(String directoryPath) {
        // File dir = new File(directoryPath);
        // for (File file : dir.listFiles()) {
        //     if (file.isFile() && file.getName().startsWith("replica")) {

        //         try (Scanner scanner = new Scanner(file)) {
        //             while (scanner.hasNextLine()) {
        //                 String line = scanner.nextLine();
        //                 if(line.startsWith("Tp at")){

        //                 }
        //             }
        //             scanner.close();
        //         } catch (FileNotFoundException e) {}
        //     }
        // }
    }

    private void readTPFiles(String directoryPath) {
        File dir = new File(directoryPath+"/files");
        tp = new int[10000];
        if (!dir.exists() || !dir.isDirectory()) {
            System.out.println("Invalid directory: " + directoryPath);
            return;
        }
        for (File file : dir.listFiles()) {
            if (file.isFile() && file.getName().startsWith("tpCli")) {
                try (Scanner scanner = new Scanner(file)) {
                    int second = 1;
                    while (scanner.hasNextLine()) {
                        String line = scanner.nextLine().trim();
                        if(second >= tpSecInit)
                            tp[second] += Integer.valueOf(line);
                        second++;
                    }
                    scanner.close();
                } catch (FileNotFoundException e) {}
            }
        }

        // tpServer = new int[numReplicas][1000];
        // dir = new File(directoryPath+"/logs");
        // if (!dir.exists() || !dir.isDirectory()) {
        //     System.out.println("Invalid directory: " + directoryPath);
        //     return;
        // }
        // for (File file : dir.listFiles()) {
        //     if (file.isFile() && file.getName().startsWith("replica")) {
        //         int tpReplica = Integer.valueOf(file.getName().replace("replica", "").replace(".txt", "").trim());
        //         try (Scanner scanner = new Scanner(file)) {
        //             while (scanner.hasNextLine()) {
        //                 String line = scanner.nextLine().trim();
        //                 if(line.startsWith("Tp at")){

        //                     // Extrair segundo da data
        //                     int tIndex = line.indexOf('T');
        //                     String timePart = line.substring(tIndex + 1, line.indexOf(' ', tIndex));
        //                     String[] timeTokens = timePart.split(":");
        //                     int second = 0;
                            
        //                     if (timeTokens.length == 3) second = Integer.valueOf(timeTokens[2]);

        //                     // Extrair valor do tp no final
        //                     String[] tokens = line.split(":");
        //                     int tpValue = Integer.valueOf(tokens[tokens.length - 1].trim());

        //                     tpServer[tpReplica][second] = tpValue;
        //                     System.out.println("rep " + tpReplica + ", sec" + second+ ": " + tpServer[tpReplica][second]);
                            
        //                 }
        //             }
        //             scanner.close();
        //         } catch (FileNotFoundException e) {}
        //     }
        // }
    }

    private void plotRecoverTime(String dir, int byz){

        String expDir = baseExpDir;
        // if(byz >= 0){
        //     expDir += "byz/behave"+byz+"/";
        // }

        File startDir = new File(expDir);
        // File name to search for
        String targetFileName = "replica1.txt";

        System.out.println(
            "algorithm\tcli\tdsSize\trep\tclev\texp#\t#clus\tacc\tget\tsend\t" + 
            "rec\treb\tHash\tvalid\tupdL\texeL\ttot\tlogS\tckpt"
        );

        // Start recursive search and scan
        searchAndScanFiles(startDir, targetFileName);
    }

    private void searchAndScanFiles(File dir, String targetFileName) {
        if (dir == null || !dir.exists()) {
            System.out.println("Directory does not exist: " + dir);
            return;
        }

        File[] files = dir.listFiles();
        if (files == null) return;

        for (File file : files) {
            if (file.isDirectory()) {
                File[] subFiles = file.listFiles();
                if (subFiles != null) {
                    for (File subFile : subFiles) {
                        if (subFile.isDirectory() && subFile.getName().equalsIgnoreCase("files")) {
                            readTPFiles(file.getAbsolutePath());
                            plotTP(file.getAbsolutePath());
                            
                        }
                    }
                }
                if(file.getName().equals("logs")){
                    // plotBreakdown(file.getAbsolutePath());
                    // plotTPServer(file.getAbsolutePath());
                    plotProfiler(file.getAbsolutePath());
                }
                searchAndScanFiles(file, targetFileName); // recursive call
            }
            // else if (file.getName().equalsIgnoreCase(targetFileName)) {
            //     // Check content of the file
            //     scanFileForLine(file);
            // }
        }
    }

    private void plotProfiler(String logsPath) {
        File dir = new File(logsPath);

        for (File file : dir.listFiles()){
            if(file.getName().contains("_top")){
                System.out.println(file.getAbsolutePath());
            }
        }
    }

    private void plotBreakdown(String logsPath) {
        File dir = new File(logsPath);

        ArrayList<Integer> sendStateTimes = new ArrayList<>();
        ArrayList<Integer> recStateTimes = new ArrayList<>();
        ArrayList<Integer> getStateTimes = new ArrayList<>();
        ArrayList<Integer> updateStateTimes = new ArrayList<>();
        ArrayList<Integer> transfStateTimes = new ArrayList<>();
        ArrayList<Integer> rebuildTimes = new ArrayList<>();
        ArrayList<Integer> calcHashTimes = new ArrayList<>();
        ArrayList<Integer> updateLogTimes = new ArrayList<>();
        ArrayList<Integer> execLogTimes = new ArrayList<>();
        ArrayList<Integer> accConnTimes = new ArrayList<>();
        ArrayList<Integer> validClusterTimes = new ArrayList<>();
        ArrayList<Integer> validStateBaseTimes = new ArrayList<>();
        ArrayList<Integer> ckptTimes = new ArrayList<>();
        ArrayList<Double> logSize = new ArrayList<>();
        ArrayList<Integer> totClusters = new ArrayList<>();

        for (File file : dir.listFiles()) {
            if(file.getName().contains("replica.txt")){
                readBreakdownValues(
                    file, 
                    sendStateTimes, 
                    getStateTimes, 
                    accConnTimes, 
                    recStateTimes,
                    updateStateTimes,
                    transfStateTimes,
                    rebuildTimes,
                    calcHashTimes,
                    updateLogTimes,
                    execLogTimes,
                    validClusterTimes,
                    validStateBaseTimes,
                    ckptTimes,
                    logSize,
                    totClusters
                );
            }
        }

        boolean isBaseline = dir.getAbsolutePath().contains("baseline");
        boolean isByz = dir.getAbsolutePath().contains("byz");

        String algo = "Skiplist";
        if(isBaseline) algo = "Baseline";

        if(isByz) algo += "-byz";


        Pattern pattern = Pattern.compile("exp#(\\d+)");
        Matcher matcher = pattern.matcher(dir.getAbsolutePath());
        String expNum = "1";
        if (matcher.find()) {
            expNum = matcher.group(1);
        }

        // Extract DS size using regex like "ds10mb"
        Matcher dsMatcher = Pattern.compile("ds\\d+(mb|gb)").matcher(dir.getAbsolutePath());
        String dsSize = dsMatcher.find() ? dsMatcher.group().replace("ds", "") : "1.5gb";

        // Número de réplicas: 4Replicas → 4
        Matcher replicasMatcher = Pattern.compile("(\\d+)Replicas").matcher(dir.getAbsolutePath());
        String replicas = replicasMatcher.find() ? replicasMatcher.group(1) : "unknown";
        
        Matcher clMatcher = Pattern.compile("cl\\d+").matcher(dir.getAbsolutePath());
        String clusterSize = clMatcher.find() ? clMatcher.group() : "unknown";

        pattern = Pattern.compile("/(\\d+)-cli/");
        matcher = pattern.matcher(dir.getAbsolutePath());
        String clientCount = matcher.find() ? matcher.group(1) : "?";


        if(dsFilter != null && !dsSize.equals(dsFilter)) return;
        if(clFilter != null && !clusterSize.equals(clFilter)) return;

        if(repf > -1 && Integer.valueOf(replicas) != repf) return;


        // double avgTp = calcAvgTP(dir.getAbsolutePath().replace("/logs", ""));
        // double avgLat = calcAvgLat(dir.getAbsolutePath().replace("/logs", ""));
        
        System.out.println(
            algo + "\t" + clientCount + "\t" + dsSize + "\t" + replicas + "\t" + clusterSize + "\t" + expNum + "\t" +
            totClusters.stream().mapToInt(Integer::intValue).sum() + "\t" + 
            avg(accConnTimes) + "\t" + 
            avg(getStateTimes) + "\t" + 
            avg(sendStateTimes) + "\t" + 
            avg(recStateTimes) + "\t" + 

            avg(rebuildTimes) + "\t" + 
            avg(calcHashTimes) + "\t" + 
            (isBaseline ? avg(validStateBaseTimes) : avg(validClusterTimes)) + "\t" + 
            avg(updateLogTimes) + "\t" + 
            avg(execLogTimes) + "\t" + 

            avg(transfStateTimes) + "\t" + 
            avgDbl(logSize) + "\t" + 
            avg(ckptTimes) + "\t" //+ avgTp  + "\t" + avgLat
        );
    }

    private void readBreakdownValues(
        File file, 
        ArrayList<Integer> sendStateTimes, 
        ArrayList<Integer> getStateTimes, 
        ArrayList<Integer> accConnTimes, 
        ArrayList<Integer> recStateTimes,
        ArrayList<Integer> updateStateTimes,
        ArrayList<Integer> transfStateTimes,
        ArrayList<Integer> rebuildTimes,
        ArrayList<Integer> calcHashTimes,
        ArrayList<Integer> updateLogTimes,
        ArrayList<Integer> execLogTimes,
        ArrayList<Integer> validClusterTimes,
        ArrayList<Integer> validStateBaseTimes,
        ArrayList<Integer> ckptTimes,
        ArrayList<Double> logSize,
        ArrayList<Integer> totClusters
    ) {

        try (Scanner scanner = new Scanner(file)) {
            
            while (scanner.hasNextLine()) {
                String line = scanner.nextLine();

                if (line.contains("time to accept connection")) {
                    accConnTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.startsWith("-- Time to get the state")) {
                    getStateTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.startsWith("-- Total time until finishing sending state")) {
                    sendStateTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.startsWith("-- Time to receive state from replica")) {
                    recStateTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.startsWith("-- Log size is") && !line.contains("Unknon")) {
                    logSize.add(Double.valueOf(line.split("is")[1].replace("MB", "").trim()));
                }

                if (line.startsWith("-- Update state took")) {
                    updateStateTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.startsWith("-- State transfer took")) {
                    transfStateTimes.add(Integer.valueOf(line.split("took")[1].replace("ms", "").trim()));
                }

                if (line.startsWith("-- Time rebuild Skiplist")) {
                    rebuildTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.startsWith("-- Time calc hashes")) {
                    calcHashTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.startsWith("-- Update state log")) {
                    updateLogTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.startsWith("-- Execute the log")) {
                    execLogTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.startsWith("-- Time to validate all clusters")) {
                    validClusterTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.startsWith("-- Time to validate state")) {
                    validStateBaseTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }

                if (line.contains("clusters from")) {
                    Pattern pattern = Pattern.compile("-- Received\\s+(\\d+)\\s+clusters\\s+from\\s+(\\d+)");
                    Matcher matcher = pattern.matcher(line);
                    if (matcher.find()) {
                        int clusterCount = Integer.parseInt(matcher.group(1));
                        totClusters.add(clusterCount);
                    }
                }

                // if (line.startsWith("-- Time to getsnapshot on checkpoint") || line.startsWith("-- Time to inc version on checkpoint")) {
                //     getSnapTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                // }
                if (line.startsWith("-- Time to take checkpoint")) {
                    ckptTimes.add(Integer.valueOf(line.split(":")[1].trim()));
                }


            }
        } catch (FileNotFoundException e) {
            System.err.println("Could not open file: " + file.getAbsolutePath());
        }
    }

    public void scanFileForLine(File file) {
        try (Scanner scanner = new Scanner(file)) {
            // Avg Time to receive state from replica
            int sum = 0, count = 0;
            // Time to update state (install and run log)
            int timeUpdate = 0;
            while (scanner.hasNextLine()) {
                String line = scanner.nextLine();
                
                if (line.startsWith("-- Time to receive state from replica")) {
                    sum += Integer.valueOf(line.split(":")[1].trim());
                    count++;
                }

                if (line.startsWith("-- Update state took")) {
                    timeUpdate = Integer.valueOf(line.split(":")[1].trim());
                }

                if (line.startsWith("-- State transfer took")) {
                    extractAndPrintInfo(file, line, (sum/count), timeUpdate);
                    break;
                }
            }
        } catch (FileNotFoundException e) {
            System.err.println("Could not open file: " + file.getAbsolutePath());
        }
    }

    public void extractAndPrintInfo(File file, String line, double avgPerRep, int timeUpdate) {
        String path = file.getAbsolutePath();

        // Determine if it's baseline
        boolean isBaseline = path.contains("/baseline/");
        boolean isByz = path.contains("/byz/");

        // Extract DS size using regex like "ds10mb"
        Matcher dsMatcher = Pattern.compile("ds\\d+(mb|gb)").matcher(path);
        String dsSize = dsMatcher.find() ? dsMatcher.group().replace("ds", "") : "1.5gb";

        // Extract ms value from line
        Matcher timeMatcher = Pattern.compile("(\\d+)ms").matcher(line);
        String time = timeMatcher.find() ? timeMatcher.group(1) : "n/a";

        Matcher clMatcher = Pattern.compile("cl\\d+").matcher(path);
        String clusterSize = clMatcher.find() ? clMatcher.group() : "unknown";

        // Número de réplicas: 4Replicas → 4
        Matcher replicasMatcher = Pattern.compile("(\\d+)Replicas").matcher(path);
        String replicas = replicasMatcher.find() ? replicasMatcher.group(1) : "unknown";

        // Número do experimento: exp#1 → 1
        Matcher expMatcher = Pattern.compile("exp#(\\d+)").matcher(path);
        String experiment = expMatcher.find() ? expMatcher.group(1) : "unknown";

    
        String result = String.format(
            "%-10s %-10s %-10s %-10s %-10s %-10s %-10s %-10s %-10s",
            isByz ? "byz" : "non-byz",
            isBaseline ? "baseline" : "skiplist",
            dsSize, clusterSize, replicas, experiment, time, avgPerRep, timeUpdate
        );

        if(clFilter != null && !result.contains("baseline") && !clusterSize.equals(clFilter)) 
            return;

        if(dsFilter != null && !dsSize.equals(dsFilter)) 
            return;

        if(repf > -1 && Integer.valueOf(replicas) != repf) return;

        System.out.println(result);
    }



    public static void main(String[] args) {
        int rep = 4, cli = 100 , cl = 5, vs = 1024, sec = 60, byzB=0, repf=-1;
        String byz = "", dss="10mb", clf=null, dsf = null, baseline="";
        rep = Integer.valueOf(args[0]);
        cli = Integer.valueOf(args[1]);
        cl = Integer.valueOf(args[2]);
        vs = Integer.valueOf(args[3]);
        sec = Integer.valueOf(args[4]);
        byz = (args[5]);
        byzB = Integer.valueOf(args[6]);
        dss = (args[7]);
        dsf = args[8];
        clf = args[9];
        repf = Integer.valueOf(args[10]);
        int tpini = Integer.valueOf(args[11]);

        String wload = args[12];

        new PlotResults(rep, cli, cl, vs, baseline, sec, byz, byzB, dss, 
        clf.equals("clf") ? null : clf, 
        dsf.equals("dsf") ? null : dsf,
        repf, tpini, wload);
    }
    
}
