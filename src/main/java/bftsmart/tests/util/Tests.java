package bftsmart.tests.util;

import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;

class seria implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    protected int i;
    protected String s;

    public seria(int i, String s) {
        this.i = i;
        this.s = s;
    }

    public int getI() {
        return i;
    }

    public String getS() {
        return s;
    }
}

class seriaex extends seria implements java.io.Externalizable {
    private static final long serialVersionUID = 1L;

    public seriaex() {
        super(0, null);
    }

    public seriaex(int i, String s) {
        super(i, s);
    }

    @Override
    public void writeExternal(ObjectOutput out) throws IOException {
        System.out.println("writeExternal");
        out.writeInt(i);
        out.writeUTF(s);
    }

    @Override
    public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
        System.out.println("readExternal");
        i = in.readInt();
        s = in.readUTF();
    }
}

public class Tests {
    
    public static void main(String[] args) {

        seriaex s = new seriaex(1, "test");
        
        try {
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            java.io.ObjectOutputStream oos = new java.io.ObjectOutputStream(baos);
            
            oos.writeObject(s);
            
            oos.flush();
            byte[] bytes = baos.toByteArray();

            java.io.ByteArrayInputStream bais = new java.io.ByteArrayInputStream(bytes);
            java.io.ObjectInputStream ois = new java.io.ObjectInputStream(bais);
            seriaex s2 = (seriaex) ois.readObject();

            System.out.println("i: " + s2.getI());
            System.out.println("s: " + s2.getS());
        } catch (IOException | ClassNotFoundException e) {
            e.printStackTrace();
        }
    }
}
