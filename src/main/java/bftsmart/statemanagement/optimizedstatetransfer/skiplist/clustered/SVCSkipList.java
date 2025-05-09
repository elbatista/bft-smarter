package bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered;

import java.util.ArrayList;
import java.util.List;

import bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated.SVNode;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated.SVSkipList;

public class SVCSkipList extends SVSkipList {

    private int clusterLevel = 1;
    
    public SVCSkipList(double probability, long seed, int maxVersions, int clusterLevel) {
        super(probability, seed, maxVersions);
        this.clusterLevel = clusterLevel;
    }

    public SVCSkipList(double probability, long seed, int maxVersions, int clusterLevel, SVNode head, SVNode tail, int version, int skipListHeight, int skipListSize) {
        this(probability, seed, maxVersions, clusterLevel);
        setHead(head, version);
        setTail(tail, version);
        currentVersion = version;
        
        for(int i = 0; i < version; i++){
            height.add(0);
            size.add(0);
        }
        height.add(skipListHeight);
        size.add(skipListSize);
    }

    public void logicalDelete(int key) {
        SVNode node = findNode(key, currentVersion);
        while(node != null) {
            node.logicalDelete();
            node = node.getUp(currentVersion);
        }
    }

    public Cluster getCluster(int index) {
        return getCluster(index, currentVersion);
    }

    public int getTotalClusters() {
        return getTotalClusters(currentVersion);
    }

    public int getTotalClusters(int version) {
        int total = 0;
        // go to the head in level clusterLevel
        SVNode current = getHead(version);
        while(current.getLevel() > clusterLevel) {
            current = current.getDown(version);
        }
        // count the number of clusters
        while(current.getRight(version) != null) {
            current = current.getRight(version);
            total++;
        }
        return total;
    }

    public Cluster getCluster(int index, int version) {

        Cluster cluster = new Cluster(index);
        cluster.setMaxVersions(maxVersions);
        cluster.setTrustedRootHash(getHead(version).getHash());

        // go to the head in level clusterLevel
        SVNode current = getHead(version);
        int currIndex = 0;
        while(current.getLevel() > clusterLevel) {
            current = current.getDown(version);
        }
        // find the node that delimits the specified cluster (by the index)
        while(currIndex < index) {
            current = current.getRight(version);
            currIndex++;
        }

        // store the key that delimits the cluster to the right
        int delimRightKey = current.getRight(version).getKey();
        cluster.setKeyDelimRight(delimRightKey);

        cluster.generateProof(current, getHead(version), version);

        // now go down to the base level of the cluster
        while(current.getDown(version) != null) {
            current = current.getDown(version);
        }
        cluster.setFirst(current);
        cluster.setNumNodesBaseLevel(numNodes(current, version, delimRightKey));

        return cluster;
    }

    private int numNodes(SVNode head, int version, int delimRightKey) {
        int n = 1;
        SVNode current = head;
        while(current.getRight(version) != null && current.getRight(version).getKey() < delimRightKey) {
            current = current.getRight(version);
            n++;
        }
        return n;
    }

    public ArrayList<Cluster> getClusters(int version, int rangeStart, int rangeEnd, List<Integer> invalidClusters) {
        ArrayList<Cluster> clusters = new ArrayList<>();

        if(invalidClusters != null && invalidClusters.size() > 0) {
            for (int i : invalidClusters) {
                Cluster cluster = getCluster(i, version);
                clusters.add(cluster);
            }
            return clusters;
        }

        for (int i = rangeStart; i <= rangeEnd; i++) {
            Cluster cluster = getCluster(i, version);
            clusters.add(cluster);
        }
        return clusters;
    }

}
