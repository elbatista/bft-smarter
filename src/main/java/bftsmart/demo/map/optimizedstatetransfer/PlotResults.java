package bftsmart.demo.map.optimizedstatetransfer;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Scanner;

public class PlotResults {

    private int[] tp = new int[1000];
    private int numReplicas = 0;
    private int numClients = 0;
    private int clusterLevel = 0;


    public PlotResults(int replicas, int cli, int cl){
        numReplicas = replicas;
        numClients = cli;
        clusterLevel = cl;
        String directoryPath = "/home/elia/bft-smarter/experiments/"+numReplicas+"Replicas/cl"+clusterLevel+"/"+numClients+"-cli/exp#1";
        readTPFiles(directoryPath);
        plotTP(directoryPath);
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
            printerOut.println(" set xtics rotate by 90 ");
            printerOut.println( "set output '"+directoryPath+"/plots/tp/tp.pdf' ");
            printerOut.println( "plot '"+directoryPath+"/plots/tp/data.dat' using ($2/1000):xtic(1) t \"BFT-SMaRter\" with lines ");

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
                } catch (FileNotFoundException e) {}
            }
        }
    }

    public static void main(String[] args) {
        int rep = 4, cli = 100 , cl = 5;

        rep = Integer.valueOf(args[0]);
        cli = Integer.valueOf(args[1]);
        cl = Integer.valueOf(args[2]);


        new PlotResults(rep,cli,cl);
    }
}
