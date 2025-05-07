package bftsmart.statemanagement.optimizedstatetransfer.skiplist.versioned;

import bftsmart.statemanagement.optimizedstatetransfer.skiplist.basic.Node;

public class VNode {
    protected int key;
    protected byte[] value;
    protected int version;
    protected VNode[] left, right, up, down;

    public VNode(){}

    public VNode(int key, byte[] value, int version, int maxVersions, boolean alloc) {
        this.key = key;
        this.value = value;
        this.version = version;
        if(alloc){
            this.left = new VNode[maxVersions+1];
            this.right = new VNode[maxVersions+1];
            this.up = new VNode[maxVersions+1];
            this.down = new VNode[maxVersions+1];
        }
    }

    public int getKey() {
        return key;
    }

    public byte[] getValue() {
        return value;
    }

    public void setValue(byte[] value) {
        this.value = value;
    }

    public VNode getUp(int version) {
        int v = version;
        while(v > getVersion() && up[v] == null) v--;
        return up[v];
    }

    public void setUp(VNode up, int version) {
        this.up[version] = up;
    }

    public VNode getDown(int version) {
        int v = version;
        while(v > getVersion() && down[v] == null) v--;
        return down[v];
    }

    public void setDown(VNode down, int version) {
        this.down[version] = down;
    }

    public int getVersion() {
        return version;
    }

    public VNode getLeft(int version)  {
        int v = version;
        while(v > getVersion() && left[v] == null) v--;
        return left[v];
    }

    public void setLeft(VNode left, int version) {
        this.left[version] = left;
    }

    public VNode getRight(int version)  {
        int v = version;
        while(v > getVersion() && right[v] == null) v--;
        return right[v];
    }

    public void setRight(VNode right, int version) {
        this.right[version] = right;
    }

    protected String keyString(){
        if(getKey() == Node.posInf) return "+oo";
        if(getKey() == Node.negInf) return "-oo"; 
        return getKey()+"";
    }

    public String toString(){
        
        String s = keyString()+"_"+getVersion();

        if(getValue() == null) s += "nil";

        // String s = keyString() + "("+getVersion()+")";
        s+="[";
        int i = 0;
        for(VNode n : right){
            // VNode n = right.get(i);
            if(n != null) s += ""+i+">"+n.keyString()+"_"+n.getVersion()+", "; 
            i++;
        }
        s+="]";

        s+="[";
        i = 0;
        for(VNode n : left){
            if(n != null) s += ""+i+"<"+n.keyString()+"_"+n.getVersion()+", "; 
            i++;
        }
        s+="]";

        return "{"+s+"}";
    }
}
