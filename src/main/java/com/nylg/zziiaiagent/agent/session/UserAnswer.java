package com.nylg.zziiaiagent.agent.session;

/**
 * 用户回答同步对象：Agent 线程阻塞等待，Controller 线程提交回答或取消。
 */
public class UserAnswer {

    private String answer;
    private volatile boolean answered;
    private volatile boolean cancelled;

    /**
     * 阻塞等待用户回答，直到收到回答、被取消或超时。
     *
     * @return 用户回答；超时、取消或中断时返回 null
     */
    public synchronized String waitForAnswer(long timeoutMs) {
        long startTime = System.currentTimeMillis();
        while (!answered && !cancelled) {
            try {
                long remaining = timeoutMs - (System.currentTimeMillis() - startTime);
                if (remaining <= 0) {
                    return null;
                }
                wait(remaining);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        if (cancelled) {
            return null;
        }
        return answer;
    }

    /**
     * @return true 表示成功提交；已回答或已取消时返回 false
     */
    public synchronized boolean setAnswer(String answer) {
        if (answered || cancelled) {
            return false;
        }
        this.answer = answer;
        this.answered = true;
        notifyAll();
        return true;
    }

    public synchronized void cancel() {
        if (answered || cancelled) {
            return;
        }
        this.cancelled = true;
        notifyAll();
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public boolean isAnswered() {
        return answered;
    }
}
