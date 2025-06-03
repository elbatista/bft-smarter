package bftsmart.demo.map.optimizedstatetransfer;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PlotResults {

    private int[] tp = new int[1000];
    private int numReplicas = 0;
    private int numClients = 0;
    private int clusterLevel = 0;
    private int seconds = 60;
    private String clFilter, dsFilter;

    private Logger logger = LoggerFactory.getLogger(this.getClass());

    public PlotResults(
        int replicas, int cli, int cl, 
        int vs, String baseline, int seconds, 
        String byz, int byzB, String dss, 
        String clFilter, String dsFilter
    ){
        numReplicas = replicas;
        numClients = cli;
        clusterLevel = cl;
        this.seconds = seconds;
        this.clFilter = clFilter;
        this.dsFilter = dsFilter;
        String directoryPath = "/home/elia/bft-smarter/experiments/" + (baseline==""?"":(baseline+"/"));

        if(byz.equals("byz")){
            directoryPath += "byz/behave"+byzB+"/";
        }
        
        directoryPath += numReplicas+"Replicas" + "/ds" + dss +  "/cl"+clusterLevel+"/vs"+vs+"/"+numClients+"-cli/exp#1";
        // readTPFiles(directoryPath);
        // plotTP(directoryPath);
        plotRecoverTime(directoryPath);
        // plotTPLatPerClients(vs,baseline);
    }
    
    private void plotTPLatPerClients(int vs, String baseline) {
        int[] clis = new int[]{50,100,150,200,250,300};
        String directoryPath = "/home/elia/bft-smarter/experiments/"+(baseline==""?"":(baseline+"/"))+numReplicas+"Replicas/cl"+clusterLevel+"/vs"+vs+"/";//+numClients+"-cli/exp#1";
        for(int cli : clis){
            // media de cada tp file, e somo todos
            double avgTp = calcAvgTP(directoryPath + cli + "-cli/exp#1");
            double avgLat = calcAvgLat(directoryPath + cli + "-cli/exp#1");
            System.out.println(avgTp + " " + avgLat);
        }
    }

    private double calcAvgLat(String directoryPath) {
        File dir = new File(directoryPath+"/files");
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
                } catch (FileNotFoundException e) {}
            }
        }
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
                    int second = 1;
                    while (scanner.hasNextLine() && second <=60) {
                        String line = scanner.nextLine().trim();
                        values.add(Integer.valueOf(line));
                        second++;
                    }
                } catch (FileNotFoundException e) {}
                sum += avg(values);
            }
        }
        return sum;
    }

    private double avg(ArrayList<Integer> values) {
        int sum = 0;
        if (values == null || values.isEmpty()) return 0;
        for (int i : values) sum += i;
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
            printerOut.println(" set xtics 50 ");
            printerOut.println(" set xrange [0:"+seconds+"] ");
            printerOut.println(" set yrange [0:40] ");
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

    private void readTPFiles(String directoryPath) {
        File dir = new File(directoryPath+"/files");
        tp = new int[1000];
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
                        tp[second] += Integer.valueOf(line);
                        second++;
                    }
                    scanner.close();
                } catch (FileNotFoundException e) {}
            }
        }
    }

    public static void main(String[] args) {
        int rep = 4, cli = 100 , cl = 5, vs = 1024, sec = 60, byzB=0;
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

        new PlotResults(rep, cli, cl, vs, baseline, sec, byz, byzB, dss, 
        clf.equals("clf") ? null : clf, 
        dsf.equals("dsf") ? null : dsf);
    }

    private void plotRecoverTime(String dir){
        File startDir = new File("/home/elia/bft-smarter/experiments");
        // File name to search for
        String targetFileName = "replica1.txt";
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
                searchAndScanFiles(file, targetFileName); // recursive call
            }
            else if (file.getName().equalsIgnoreCase(targetFileName)) {
                // Check content of the file
                scanFileForLine(file);
            }
        }
    }

    public void scanFileForLine(File file) {
        try (Scanner scanner = new Scanner(file)) {
            while (scanner.hasNextLine()) {
                String line = scanner.nextLine();
                if (line.startsWith("-- State transfer took")) {
                    extractAndPrintInfo(file, line);
                    break;
                }
            }
        } catch (FileNotFoundException e) {
            System.err.println("Could not open file: " + file.getAbsolutePath());
        }
    }

    public void extractAndPrintInfo(File file, String line) {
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
            "%-10s %-10s %-10s %-10s %-10s %-10s %-10s",
            isByz ? "byz" : "non-byz",
            isBaseline ? "baseline" : "skiplist",
            dsSize, time, clusterSize, replicas, experiment
        );

        if(clFilter != null && !result.contains("baseline") && !clusterSize.equals(clFilter)) 
            return;

        if(dsFilter != null && !dsSize.equals(dsFilter)) 
            return;

        System.out.println(result);
    }

}
