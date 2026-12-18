package com.bochun.padmapper;

import java.util.ArrayDeque;

final class Diagnostics {
    private static final int CAPACITY = 160;
    private final ArrayDeque<String> lines = new ArrayDeque<>();
    boolean enabled;
    long start;
    final Metric keyInput = new Metric(), motionInput = new Metric(), tick = new Metric(), send = new Metric();
    long droppedMotion,droppedKey;
    long mouseMoves, dragMoves, leftEdges, rightEdges, errors;
    static final class Metric {
        long n, sum, max, over32;
        void add(long ms) { ms=Math.max(0,ms); n++; sum+=ms; max=Math.max(ms,max); if(ms>=32)over32++; }
        void clear(){ n=sum=max=over32=0; }
        String text(){ return n==0?"无样本":"次数 "+n+" / 平均 "+sum/n+"ms / 最大 "+max+"ms / ≥32ms "+over32; }
    }
    void begin(long now) {
        lines.clear(); start=now; keyInput.clear();motionInput.clear(); droppedMotion=droppedKey=0; tick.clear(); send.clear();
        mouseMoves=dragMoves=leftEdges=rightEdges=errors=0; enabled=true;
        log(now,"开始记录（不记录屏幕、文字内容和普通按键值）");
    }
    void log(long now,String s) {
        if(!enabled)return;
        if(lines.size()==CAPACITY)lines.removeFirst();
        lines.addLast("+"+Math.max(0,now-start)+"ms "+s);
    }
    void end(long now){log(now,"停止记录");enabled=false;}
    String snapshot(){
        StringBuilder b=new StringBuilder("PadMapper 0.10 诊断\n")
           .append("状态：").append(enabled?"记录中":"已停止").append('\n')
           .append("摇杆/扳机轴→回调：").append(motionInput.text()).append(" / 丢弃 ").append(droppedMotion).append('\n')
           .append("按键→回调：").append(keyInput.text()).append(" / 丢弃 ").append(droppedKey).append('\n')
           .append("摇杆活动时循环间隔（目标约 12ms）：").append(tick.text()).append('\n')
           .append("发送→内核返回：").append(send.text()).append('\n')
           .append("已写入：移动 ").append(mouseMoves).append(" / 按住左键移动 ").append(dragMoves)
           .append(" / 左键变化 ").append(leftEdges).append(" / 右键变化 ").append(rightEdges)
           .append(" / 写入失败 ").append(errors).append("\n\n");
        for(String s:lines)b.append(s).append('\n');
        return b.toString();
    }
}
