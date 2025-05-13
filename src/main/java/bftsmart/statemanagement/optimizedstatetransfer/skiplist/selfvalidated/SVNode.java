package bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated;

import java.nio.ByteBuffer;
import org.apache.commons.lang3.ArrayUtils;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.versioned.VNode;

public class SVNode extends VNode {
    private byte[] hash;
    private SVNode[] left, right, up, down;
    private int level;
    private int [] height; // how many nodes above this one (only for SENTINEL nodes in the base level)
    private int height2; // how many nodes above this one (only for nodes in the base level)
    private boolean deleted = false;

    public SVNode(int key, byte[] value, int level, int version, int maxVersions) {
        super(key, value, version, maxVersions, false);
        this.level = level;
        this.height = new int[maxVersions+1];
        this.left = new SVNode[maxVersions+1];
        this.right = new SVNode[maxVersions+1];
        this.up = new SVNode[maxVersions+1];
        this.down = new SVNode[maxVersions+1];
    }

    public void logicalDelete() {
        deleted = true;
    }

    public boolean isDeleted() {
        return deleted;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof SVNode)) return false;
        SVNode n = (SVNode) o;
        return n.getKey() == getKey() && n.getLevel() == getLevel();
    }

    public SVNode(int key, byte[] value, int level, int version, int maxVersions, int height) {
        this(key, value, level, version, maxVersions);
        if(isSentinel()) this.height[version] = height;
        else this.height2 = height;
    }

    public int getHeight(int v) {
        if(isSentinel()) return height[v];
        return height2;
    }

    public void setHeight(int height, int v) {
        if(isSentinel()) this.height[v] = height;
        else this.height2 = height;
    }

    public void incrementHeight(int v) {
        if(isSentinel())
            height[v]++;
        else
            height2++;
    }

    public void setHash(byte [] hash) {
        this.hash = hash;
    }

    public int getLevel() {
        return level;
    }

    public byte [] getHash() {
        return hash;
    }

    public SVNode getUp(int version) {
        int v = version;
        while(v > getVersion() && up[v] == null) v--;
        return up[v];
    }

    public void setUp(SVNode up, int version) {
        this.up[version] = up;
    }

    public SVNode getDown(int version) {
        int v = version;
        while(v > getVersion() && down[v] == null) v--;
        return down[v];
    }

    public void setDown(SVNode down, int version) {
        this.down[version] = down;
    }

    public SVNode getLeft(int version)  {
        int v = version;
        while(v > getVersion() && left[v] == null) v--;
        return left[v];
    }

    public void setLeft(SVNode left, int version) {
        this.left[version] = left;
    }

    public SVNode getRight(int version)  {
        int v = version;
        while(v > getVersion() && right[v] == null) v--;
        return right[v];
    }

    public void setRight(SVNode right, int version) {
        this.right[version] = right;
    }

    public String keyStringSimpl() {
        return keyString() + "l"+getLevel()+"v"+getVersion();//
    }

    public String toString(){
        
        String s = keyStringSimpl();

        if(getValue() == null) s += "nil";

        // s+="[";
        // int i = 0;
        // for(SVNode n : right){
        //     if (n != null) s += ""+i+" > "+n.keyStringSimpl()+", "; 
        //     i++;
        // }
        // s+="]";

        // s+="[";
        // i = 0;
        // for(SVNode n : left){
        //     if (n != null) s += ""+i+" < "+n.keyStringSimpl()+", "; 
        //     i++;
        // }
        // s+="]";

        return (isDeleted()? "[DELETED] " : "") + "SV{"+s+"} ";
    }

    public byte[] getBytes() {
        // return ByteBuffer.allocate(4).putInt(getKey()).array();
        // ByteBuffer buffer = ByteBuffer.allocate(Integer.BYTES);
        // buffer.putInt(getKey());
        // buffer.rewind();
        byte[] key = ByteBuffer.allocate(4).putInt(getKey()).array();
        byte[] value = getValue();
        return ArrayUtils.addAll(key, value);

        // int valueLength = 0;
        // if(value != null) {
        //     valueLength = value.length;
        // }
        // byte[] concat = new byte[key.length + valueLength];
        // ByteBuffer buffer2 = ByteBuffer.wrap(concat);
        // buffer2.put(key);
        // if(valueLength > 0) buffer2.put(value);
        // concat = buffer2.array();
        // return concat;
    }

    public boolean isSentinel() {
        return isNegInf() || isPosInf();
    }

    public boolean isPosInf() {
        return getKey() == Integer.MAX_VALUE;
    }

    public boolean isNegInf() {
        return getKey() == Integer.MIN_VALUE;
    }
}
