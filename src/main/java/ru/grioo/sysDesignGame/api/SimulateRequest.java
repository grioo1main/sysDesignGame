package ru.grioo.sysDesignGame.api;

public class SimulateRequest {
    long time;
    int type;
    boolean photo ;
    boolean sound;
    boolean video;

    public long getTime() {
        return time;
    }

    public void setTime(long time) {
        this.time = time;
    }

    public int getType() {
        return type;
    }

    public void setType(int type) {
        this.type = type;
    }

    public SimulateRequest(long time, int type, boolean photo, boolean sound, boolean video) {
        this.time = time;
        this.type = type;
        this.photo = photo;
        this.sound = sound;
        this.video = video;
    }

    public SimulateRequest(long time, int type) {
        this.time = time;
        this.type = type;
        this.photo = false;
        this.sound = false;
        this.video = false;
    }
}
