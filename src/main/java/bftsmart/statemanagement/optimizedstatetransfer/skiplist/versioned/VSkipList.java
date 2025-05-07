package bftsmart.statemanagement.optimizedstatetransfer.skiplist.versioned;

import java.util.ArrayList;
import java.util.Random;

import bftsmart.statemanagement.optimizedstatetransfer.skiplist.basic.Node;

public class VSkipList {
    protected int currentVersion;
    private VNode[] head, tail;
    protected ArrayList<Integer> size;
    protected ArrayList<Integer> height;
    protected double probability;
    protected Random random;
    protected int maxVersions;

    public VSkipList(double probability, long seed, int maxVersions)  {
        this.currentVersion = 0;
        this.probability = probability;
        this.maxVersions = maxVersions;
        this.random = new Random(seed);
        this.size = new ArrayList<Integer>();
        this.height = new ArrayList<Integer>();
        this.head = new VNode[maxVersions+1];
        this.tail = new VNode[maxVersions+1];

        // Create -oo and +oo versioned nodes
        VNode vn1 = new VNode(Node.negInf, null, currentVersion, maxVersions, true);
        VNode vn2 = new VNode(Node.posInf, null, currentVersion, maxVersions, true);

        // Link -oo and +oo nodes in version 0
        vn1.setRight(vn2, currentVersion);
        vn2.setLeft(vn1, currentVersion);

        // Initialize head and tail
        head[0] = vn1;
        tail[0] = vn2;

        // Initialize size and height
        size.add(0);
        height.add(0);
    }

    public int getHeight() {
        return height.get(currentVersion);
    }

    public int getCurrentVersion() {
        return currentVersion;
    }
    
    public int size(int version) {
        return size.get(version);
    }

    public int size() {
        return size.get(currentVersion);
    }

    private VNode search(int key, int version)  {
        VNode p = head[version];
        while (true) {
            // Move to the right in the current list
            while (p.getRight(version).getKey() != Node.posInf && p.getRight(version).getKey() <= key) {
                p = p.getRight(version);
                // System.out.println("visited "+ p);
            }

            // Go down one level if possible
            if (p.getDown(version) != null) {
                p = p.getDown(version);
                // System.out.println("visited "+ p);
            }
            else {
                break;
            }
        }
        return p;
    }

    public int increaseVersion() {
        int prev = currentVersion;
        currentVersion++;
        size.add(size.get(prev));
        height.add(height.get(prev));
        head[currentVersion] = head[prev];
        tail[currentVersion] = tail[prev];
        return prev;
    }

    public byte[] find(int key, int version)  {
        VNode p = search(key, version);

        if (p.getKey() == key)
            return p.getValue();
        else
            return null;
    }

    public VNode findNode(int key, int version)  {
        VNode p = search(key, version);

        if (p.getKey() == key)
            return p;
        else
            return null;
    }

    public byte[] find(int key)  {
        return find(key, currentVersion);
    }

    public VNode findNode(int key)  {
        return findNode(key, currentVersion);
    }

    // returns:
    // -1 - error
    //  0 - value inserted (key was not present)
    //  1 - value was updated (key already existed)
    public int insert(int key, byte[] value)  {
        VNode search_node, new_node;
        int i;

        try {

            search_node = search(key, currentVersion);

            // System.out.println("first search is " + search_node);

            // Check if key is already in the list
            if (search_node.getKey() == key) {
                // System.out.println("entrou no if de updt");

                // If key found, update the value and we are done...
                if(search_node.getVersion() == currentVersion){
                    // System.out.println("entrou no if de mesma versao");
                    // System.out.println(search_node);
                    search_node.setValue(value);
                    return 1;
                }
                // System.out.println("nao entrou no if de mesma versao");
                // System.out.println(search_node);

                // if existing node is in different version
                // we create a new node in current version
                new_node = new VNode(key, value, currentVersion, maxVersions, true);
                new_node.setRight(search_node.getRight(currentVersion), currentVersion);
                new_node.setLeft(search_node.getLeft(currentVersion), currentVersion);
                new_node.setUp(search_node.getUp(currentVersion), currentVersion);
                new_node.setDown(search_node.getDown(currentVersion), currentVersion);
                search_node.getRight(currentVersion).setLeft(new_node, currentVersion);
                search_node.getLeft(currentVersion).setRight(new_node, currentVersion);
                if(search_node.getUp(currentVersion) != null) search_node.getUp(currentVersion).setDown(new_node, currentVersion);
                // System.out.println("eh update com cow, novo node: "+new_node);
                return 1;
            }

            // System.out.println("nao eh updt, eh insert novo node");

            // Insert new node into the lowest level after the resulting search node:
            new_node = new VNode(key, value, currentVersion, maxVersions, true);
            new_node.setLeft(search_node, currentVersion);
            new_node.setRight(search_node.getRight(currentVersion), currentVersion);
            search_node.getRight(currentVersion).setLeft(new_node, currentVersion);
            search_node.setRight(new_node, currentVersion);
            // System.out.println("novo node " + new_node);

            i = 0; // Current level = 0

            while (random.nextDouble() < probability) {
            // while (i < fixedLevelsByKey(key)) {
                // Check if we need to increase the height of the -oo and +oo "pillars
                if (i >= height.get(currentVersion)) {
                    newTopLayer();
                }

                // Find the first left node with an UP pointer
                while (search_node.getUp(currentVersion) == null) {
                    search_node = search_node.getLeft(currentVersion);
                }
                // make p point to the node above
                search_node = search_node.getUp(currentVersion);

                // Add one more (k,*) to the column
                VNode new_node_level_i = new VNode(key, null, currentVersion, maxVersions, true);   // Only key is relevant
                new_node_level_i.setLeft(search_node, currentVersion);
                new_node_level_i.setRight(search_node.getRight(currentVersion), currentVersion);
                new_node_level_i.setDown(new_node, currentVersion);
                search_node.getRight(currentVersion).setLeft(new_node_level_i, currentVersion);
                search_node.setRight(new_node_level_i, currentVersion);
                new_node.setUp(new_node_level_i, currentVersion);

                new_node = new_node_level_i; // Set q up for the next iteration
                i = i + 1; // Increase the level
            }

            size.set(currentVersion, size.get(currentVersion)+1);
            return 0;
        }
        catch (Exception e){
            e.printStackTrace();
            return -1;
        }
    }

    public void printVertical() {
        printVertical(currentVersion);
    }

    public void printVertical(int version) {
        String s = "";
        VNode p = head[version];

        while ( p.getDown(version) != null ) p = p.getDown(version);

        while ( p != null ){
            s = getOneColumn(p, version);
            System.out.println(s);
            p = p.getRight(version);
        }
    }

    private String getOneColumn(VNode p, int version){
        String s = "";
        while ( p != null ){
            s = s + p + "\t ";
            p = p.getUp(version);
        }
        return(s);
    }

    private void newTopLayer() {
        VNode hn, tn;
        hn = new VNode(Node.negInf, null, currentVersion, maxVersions, true);
        tn = new VNode(Node.posInf, null, currentVersion, maxVersions, true);

        // Link the new header and tail nodes
        hn.setRight(tn, currentVersion);
        tn.setLeft(hn, currentVersion);

        // Link the new header and tail nodes to previous head and tail nodes
        hn.setDown(head[currentVersion], currentVersion);
        tn.setDown(tail[currentVersion], currentVersion);
        head[currentVersion].setUp(hn, currentVersion);
        tail[currentVersion].setUp(tn, currentVersion);

        head[currentVersion] = hn;
        tail[currentVersion] = tn;

        height.set(currentVersion, height.get(currentVersion)+1);
    }

    public VNode getHead() {
        return head[currentVersion];
    }

    @SuppressWarnings("unused")
    private int fixedLevelsByKey(int key){
        switch (key) {
            case 1:   return 1;
            case 2: return 0;
            case 3: return 0;
            case 4:   return 2;
            default:  return 0;
        }
    }

    // public void buildExample(){
    //     // torre do 1
    //     VNode n1_l0 = new VNode(1, "1", 0);
    //     VNode n1_l1 = new VNode(1, null, 0);
    //     n1_l0.setUp(n1_l1, 0);
    //     n1_l1.setDown(n1_l0, 0);

    //     // torre do 3
    //     VNode n3_l0 = new VNode(3, "3", 0);

    //     // torre do 2
    //     VNode n2_l0 = new VNode(2, "2", 1);

    //     // torre do 4
    //     VNode n4_l0 = new VNode(4, "4", 2);
    //     VNode n4_l1 = new VNode(4, null, 2);
    //     VNode n4_l2 = new VNode(4, null, 2);
    //     n4_l0.setUp(n4_l1, 2);
    //     n4_l1.setDown(n4_l0, 2);
    //     n4_l1.setUp(n4_l2, 2);
    //     n4_l2.setDown(n4_l1, 2);

    //     // torre do -8
    //     VNode hn_l0 = head.get(0);
    //     VNode hn_l1 = new VNode(Node.negInf, null, 0);
    //     VNode hn_l2 = new VNode(Node.negInf, null, 2);
    //     hn_l0.setUp(hn_l1, 0);
    //     hn_l1.setDown(hn_l0, 0);
    //     hn_l1.setUp(hn_l2, 2);
    //     hn_l2.setDown(hn_l1, 2);

    //     // torre do +8
    //     VNode tn_l0 = tail.get(0);
    //     VNode tn_l1 = new VNode(Node.posInf, null, 0);
    //     VNode tn_l2 = new VNode(Node.posInf, null, 2);
    //     tn_l0.setUp(tn_l1, 0);
    //     tn_l1.setDown(tn_l0, 0);
    //     tn_l1.setUp(tn_l2, 2);
    //     tn_l2.setDown(tn_l1, 2);

    //     // conecta nivel 0 em todas as 3 versoes
    //     hn_l0.setRight(n1_l0, 0);
    //     n1_l0.setLeft(hn_l0, 0);
    //     n1_l0.setRight(n3_l0, 0);
    //     n3_l0.setLeft(n1_l0, 0);
    //     n3_l0.setRight(tn_l0, 0);
    //     tn_l0.setLeft(n3_l0, 0);

    //     n1_l0.setRight(n2_l0, 1);
    //     n2_l0.setLeft(n1_l0, 1);
    //     n2_l0.setRight(n3_l0, 1);

    //     n3_l0.setRight(n4_l0, 2);
    //     n4_l0.setLeft(n3_l0, 2);
    //     n4_l0.setRight(tn_l0, 2);
    //     tn_l0.setLeft(n4_l0, 2);

    //     // conecta nivel 1
    //     hn_l1.setRight(n1_l1, 0);
    //     n1_l1.setLeft(hn_l1, 0);
    //     n1_l1.setRight(tn_l1,0);
    //     tn_l1.setLeft(n1_l1, 0);

    //     n1_l1.setRight(n4_l1, 2);
    //     n4_l1.setLeft(n1_l1,2);
    //     n4_l1.setRight(tn_l1,2);
    //     tn_l1.setLeft(n4_l1, 2);

    //     // nivel 2
    //     hn_l2.setRight(n4_l2, 2);
    //     n4_l2.setLeft(hn_l2, 2);
    //     n4_l2.setRight(tn_l2, 2);
    //     tn_l2.setLeft(n4_l2,2);

    //     head.put(0, hn_l1);
    //     head.put(1, hn_l1);
    //     head.put(2, hn_l2);

    //     tail.put(0, tn_l1);
    //     tail.put(1, tn_l1);
    //     tail.put(2, tn_l2);

    //     currentVersion = 2;

    // }

}
