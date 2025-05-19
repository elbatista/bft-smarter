package bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;

import bftsmart.statemanagement.optimizedstatetransfer.skiplist.basic.Node;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.versioned.VSkipList;

public class SVSkipList extends VSkipList {
    private SVNode[] head, tail;
    private SVNode headBottom, tailBottom;
    private MessageDigest md;
    public SVSkipList(double probability, long seed, int maxVersions) {
        super(probability, seed, maxVersions);
        this.head = new SVNode[maxVersions+1];
        this.tail = new SVNode[maxVersions+1];
        try {
            this.md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            e.printStackTrace();
        }

        // Create -oo and +oo versioned nodes
        SVNode vn1 = new SVNode(Node.negInf, null, 0, currentVersion, maxVersions);
        headBottom = vn1;
        SVNode vn2 = new SVNode(Node.posInf, null, 0, currentVersion, maxVersions);
        tailBottom = vn2;
        SVNode vn3 = new SVNode(Node.negInf, null, 1, currentVersion, maxVersions);
        SVNode vn4 = new SVNode(Node.posInf, null, 1, currentVersion, maxVersions);

        // Link -oo and +oo nodes in version 0
        vn1.setRight(vn2, currentVersion);
        vn2.setLeft(vn1, currentVersion);
        vn3.setRight(vn4, currentVersion);
        vn4.setLeft(vn3, currentVersion);
        vn1.setUp(vn3, currentVersion);
        vn2.setUp(vn4, currentVersion);
        vn3.setDown(vn1, currentVersion);
        vn4.setDown(vn2, currentVersion);

        vn1.incrementHeight(currentVersion);
        vn2.incrementHeight(currentVersion);

        // Initialize head and tail
        head[0] = vn3;
        tail[0] = vn4;
    }

    public int increaseVersion() {
        int prev = currentVersion;
        currentVersion++;
        size.add(size.get(prev));
        height.add(height.get(prev));
        head[currentVersion] = head[prev];
        tail[currentVersion] = tail[prev];
        headBottom.setHeight(headBottom.getHeight(prev), currentVersion);
        tailBottom.setHeight(tailBottom.getHeight(prev), currentVersion);
        return prev;
    }

    private SVNode search(int key, int version)  {
        SVNode p = head[version];
        while (true) {
            // Move to the right in the current list
            while (p.getRight(version).getKey() != Node.posInf && p.getRight(version).getKey() <= key) {
                p = p.getRight(version);
            }

            // Go down one level if possible
            if (p.getDown(version) != null) {
                p = p.getDown(version);
            }
            else {
                break;
            }
        }
        return p;
    }

    public byte[] find(int key, int version)  {
        SVNode p = search(key, version);

        if (p.getKey() == key)
            return p.getValue();
        else
            return null;
    }

    public SVNode findNode(int key, int version)  {
        SVNode p = search(key, version);

        if (p.getKey() == key)
            return p;
        else
            return null;
    }

    public byte[] find(int key)  {
        return find(key, currentVersion);
    }

    public SVNode findNode(int key)  {
        return findNode(key, currentVersion);
    }

    private void newTopLayer() {
        SVNode hn, tn;
        hn = new SVNode(Node.negInf, null, head[currentVersion].getLevel()+1, currentVersion, maxVersions);
        tn = new SVNode(Node.posInf, null, tail[currentVersion].getLevel()+1, currentVersion, maxVersions);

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

        headBottom.incrementHeight(currentVersion);
        tailBottom.incrementHeight(currentVersion);

        height.set(currentVersion, height.get(currentVersion)+1);
    }

    // returns:
    // -1 - error
    //  0 - value inserted (key was not present)
    //  1 - value was updated (key already existed)
    public int insert(int key, byte[] value)  {
        SVNode search_node, new_node;
        int i;

        try {

            search_node = search(key, currentVersion);

            // Check if key is already in the list
            if (search_node.getKey() == key) {

                // If key found, update the value and we are done...
                if(search_node.getVersion() == currentVersion){
                    search_node.setValue(value);
                    search_node.setHash(md.digest(search_node.getBytes()));
                    return 1;
                }

                // if existing node is in different version
                // we create a new node in current version
                new_node = new SVNode(key, value, search_node.getLevel(), currentVersion, maxVersions, search_node.getHeight(currentVersion));
                new_node.setRight(search_node.getRight(currentVersion), currentVersion);
                new_node.setLeft(search_node.getLeft(currentVersion), currentVersion);
                new_node.setUp(search_node.getUp(currentVersion), currentVersion);
                new_node.setDown(search_node.getDown(currentVersion), currentVersion);
                search_node.getRight(currentVersion).setLeft(new_node, currentVersion);
                search_node.getLeft(currentVersion).setRight(new_node, currentVersion);
                if(search_node.getUp(currentVersion) != null) search_node.getUp(currentVersion).setDown(new_node, currentVersion);
                new_node.setHash(md.digest(new_node.getBytes()));
                return 1;
            }

            // Insert new node into the lowest level after the resulting search node:
            new_node = new SVNode(key, value, 0, currentVersion, maxVersions);
            new_node.setLeft(search_node, currentVersion);
            new_node.setRight(search_node.getRight(currentVersion), currentVersion);
            search_node.getRight(currentVersion).setLeft(new_node, currentVersion);
            search_node.setRight(new_node, currentVersion);
            new_node.setHash(md.digest(new_node.getBytes()));

            i = 0; // Current level = 0

            SVNode newNodeBottom = new_node;

            while (random.nextDouble() < probability) {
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
                SVNode new_node_level_i = new SVNode(key, null, i+1, currentVersion, maxVersions);   // Only key is relevant
                new_node_level_i.setLeft(search_node, currentVersion);
                new_node_level_i.setRight(search_node.getRight(currentVersion), currentVersion);
                new_node_level_i.setDown(new_node, currentVersion);
                search_node.getRight(currentVersion).setLeft(new_node_level_i, currentVersion);
                search_node.setRight(new_node_level_i, currentVersion);
                new_node.setUp(new_node_level_i, currentVersion);

                new_node = new_node_level_i; // Set q up for the next iteration
                i = i + 1; // Increase the level
                newNodeBottom.incrementHeight(currentVersion); // Increase the height of the node in the bottom layer
            }

            size.set(currentVersion, size.get(currentVersion)+1);
            return 0;
        }
        catch (Exception e){
            e.printStackTrace();
            return -1;
        }
    }

    public void printVertical(int version) {
        String s = "";
        SVNode p = head[version];

        while ( p.getDown(version) != null ) p = p.getDown(version);

        while ( p != null ){
            s = getOneColumn(p, version);
            System.out.println(s);
            p = p.getRight(version);
        }
    }

    private String getOneColumn(SVNode p, int version){
        String s = "";
        while ( p != null ){
            s = s + p + " ";
            p = p.getUp(version);
        }
        return(s);
    }

    public void computeHashes(){
        SVNode current = head[currentVersion];
        computeHashRecursivelly(current, currentVersion, false);
    }
    
    public void computeHashes(int version){
        SVNode current = head[version];
        computeHashRecursivelly(current, version, false);
    }

    public byte[] computeHashRecursivelly(SVNode node, int version, boolean calcLeaves){
        // if is inner node
        //      hash = h(for all children y: computeHashes(y))
        // else
        //      hash = h(key, value)
        // return hash
        
        if(node.getDown(version) != null){
            int right = (node.getRight(version) == null) ? Node.posInf : node.getRight(version).getKey();
            SVNode aux = node.getDown(version);
            ArrayList<byte[]> hashes = new ArrayList<>();
            int concatsize = 0;
            while (aux != null && aux.getKey() < right){
                byte[] hash = computeHashRecursivelly(aux, version, calcLeaves);
                concatsize += hash.length;
                hashes.add(hash);
                aux = aux.getRight(version);
            }
            byte [] concat = new byte[concatsize];
            int i = 0;
            for(byte[] hash : hashes){
                for(byte b : hash){
                    concat[i] = b;
                    i++;
                }
            }
            node.setHash(md.digest(concat));
        }
        else if(calcLeaves || node.getHash() == null){
            node.setHash(md.digest(node.getBytes()));
        }
        return node.getHash();
    }

    public SVNode getHead() {
        return head[currentVersion];
    }

    protected void setHead(SVNode n, int v) {
        head[v] = n;
    }

    protected void setTail(SVNode n, int v) {
        tail[v] = n;
    }

    public SVNode getHead(int v) {
        return head[v];
    }
}
