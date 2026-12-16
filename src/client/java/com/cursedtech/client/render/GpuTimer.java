package com.cursedtech.client.render;

import org.lwjgl.opengl.GL;
import static org.lwjgl.opengl.GL33.*;

/** Non-blocking GL_TIME_ELAPSED ring. Only read an available result; never wait for GPU. */
public final class GpuTimer implements AutoCloseable {
    private final int[] ids=new int[4];
    private final boolean[] pending=new boolean[4];
    private final long[] sequence=new long[4];
    private long issued,received;
    private int active=-1;
    private double latest=-1;
    public static boolean supported(){
        var caps=GL.getCapabilities();
        return caps.OpenGL33||caps.GL_ARB_timer_query;
    }
    public boolean begin(){
        if(active>=0||!supported()||glGetQueryi(GL_TIME_ELAPSED,GL_CURRENT_QUERY)!=0)return false;
        poll();
        for(int i=0;i<ids.length;i++){
            if(pending[i])continue;
            if(ids[i]==0)ids[i]=glGenQueries();
            glBeginQuery(GL_TIME_ELAPSED,ids[i]);active=i;return true;
        }
        return false;
    }
    public void end(){
        if(active<0)return;
        glEndQuery(GL_TIME_ELAPSED);
        pending[active]=true;sequence[active]=++issued;active=-1;
    }
    /** Changes only when a new completed GPU result becomes available. */
    public long sampleId(){return received;}
    public double poll(){
        for(int i=0;i<ids.length;i++){
            if(!pending[i]||glGetQueryObjecti(ids[i],GL_QUERY_RESULT_AVAILABLE)==0)continue;
            long ns=glGetQueryObjectui64(ids[i],GL_QUERY_RESULT);
            if(sequence[i]>received){received=sequence[i];latest=ns/1e6;}
            pending[i]=false;
        }
        return latest;
    }
    @Override public void close(){
        end();
        for(int i=0;i<ids.length;i++){if(ids[i]!=0)glDeleteQueries(ids[i]);ids[i]=0;pending[i]=false;}
        issued=received=0;latest=-1;
    }
}
