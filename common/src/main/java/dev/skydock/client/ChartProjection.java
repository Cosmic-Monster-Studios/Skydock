package dev.skydock.client;

/**
 * Where world blocks fall on the chart: the view's centre in blocks, its zoom in blocks per GUI pixel and the map's middle on screen.
 * World x runs right and world z runs down the chart.
 */
public record ChartProjection(double centreX, double centreZ, int zoom, double middleX, double middleY) {
    public double screenX(double worldX) { return middleX + (worldX - centreX) / zoom; }
    public double screenY(double worldZ) { return middleY + (worldZ - centreZ) / zoom; }
    /** The block column under a screen x. */
    public int worldX(double screenX) { return (int) Math.floor(centreX + (screenX - middleX) * zoom); }
    public int worldZ(double screenY) { return (int) Math.floor(centreZ + (screenY - middleY) * zoom); }
}
