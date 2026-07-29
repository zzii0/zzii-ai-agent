package com.nylg.zziiaiagent.chatMemory;

import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.io.Output;
import org.objenesis.strategy.StdInstantiatorStrategy;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 基于文件持久化的对话记忆实现。
 * 使用 Kryo 序列化框架将对话消息列表存储到本地文件系统中。
 * 每个对话（由 conversationId 标识）对应一个独立的 `.kryo` 文件，
 * 存储在指定的基础目录下。
 * @see ChatMemory
 * @see Kryo
 */
public class FileBasedChatMemory implements ChatMemory {

    /**
     * 存储对话文件的根目录路径。
     */
    private final String BASE_DIR;

    /**
     * Kryo 序列化器实例，用于对象的序列化与反序列化。
     */
    private static final Kryo kryo = new Kryo();

    // 静态初始化块：配置 Kryo 序列化行为
    static {
        // 不强制要求类注册，便于存储任意 Message 子类
        kryo.setRegistrationRequired(false);
        // 设置实例化策略，解决部分类无默认构造函数的实例化问题
        kryo.setInstantiatorStrategy(new StdInstantiatorStrategy());
    }

    /**
     * 构造一个 FileBasedChatMemory 实例，指定存储根目录。
     * 如果目录不存在，则自动创建。
     * @param dir 存储对话文件的根目录路径
     */
    public FileBasedChatMemory(String dir) {
        this.BASE_DIR = dir;
        File baseDir = new File(dir);
        if (!baseDir.exists()) {
            baseDir.mkdirs(); // 递归创建目录
        }
    }

    /**
     * 向指定对话中添加单条消息。
     *
     * @param conversationId 对话唯一标识
     * @param message        要添加的消息
     */
    @Override
    public void add(String conversationId, Message message) {
        // 将单条消息转成列表，复用批量添加逻辑
        saveConversation(conversationId, List.of(message));
    }

    /**
     * 向指定对话中添加多条消息。
     * <p>
     * 获取当前对话的现有消息列表，将新消息追加到末尾，
     * 然后整体保存回文件。
     * </p>
     *
     * @param conversationId 对话唯一标识
     * @param messages       要添加的消息列表
     */
    @Override
    public void add(String conversationId, List<Message> messages) {
        // 获取当前对话已有的消息列表（若文件不存在则返回空列表）
        List<Message> messageList = getOrCreateConversation(conversationId);
        // 追加新消息
        messageList.addAll(messages);
        // 将完整列表保存回文件
        saveConversation(conversationId, messageList);
    }

    /**
     * 获取指定对话的完整消息列表。
     *
     * @param conversationId 对话唯一标识
     * @return 消息列表，若对话不存在则返回空列表（非 null）
     */
    @Override
    public List<Message> get(String conversationId) {
        return getOrCreateConversation(conversationId);
    }

    /**
     * 清除（删除）指定对话的所有消息记录。
     * <p>
     * 直接删除对应的 `.kryo` 文件。
     * </p>
     *
     * @param conversationId 对话唯一标识
     */
    @Override
    public void clear(String conversationId) {
        File file = getConversationFile(conversationId);
        if (file.exists()) {
            // 删除文件
            file.delete();
        }
    }

    /**
     * 获取或创建指定对话的消息列表。
     * <p>
     * 如果对应的文件存在，则反序列化读取其中的消息列表；
     * 否则返回一个空列表。
     * </p>
     *
     * @param conversationId 对话唯一标识
     * @return 消息列表（新建的 ArrayList 实例）
     */
    private List<Message> getOrCreateConversation(String conversationId) {
        File file = getConversationFile(conversationId);
        List<Message> messages = new ArrayList<>(); // 默认空列表
        if (file.exists()) {
            // 使用 Kryo 从文件中读取消息列表
            try (Input input = new Input(new FileInputStream(file))) {
                // 注意：这里读取时假定存储的正是 ArrayList<Message> 类型
                messages = kryo.readObject(input, ArrayList.class);
            } catch (IOException e) {
                // 异常处理：打印堆栈，返回空列表
                e.printStackTrace();
            }
        }
        return messages;
    }

    /**
     * 将指定对话的消息列表持久化到文件。
     * <p>
     * 使用 Kryo 将整个 List 序列化并写入对应 conversationId 的 `.kryo` 文件。
     * </p>
     *
     * @param conversationId 对话唯一标识
     * @param messages       需要保存的消息列表
     */
    private void saveConversation(String conversationId, List<Message> messages) {
        File file = getConversationFile(conversationId);
        // 使用 try-with-resources 确保 Output 流正确关闭
        try (Output output = new Output(new FileOutputStream(file))) {
            // 将消息列表序列化到文件
            kryo.writeObject(output, messages);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * 根据 conversationId 构造对应的文件对象。
     * <p>
     * 文件命名规则：{conversationId}.kryo，存放在 BASE_DIR 目录下。
     * </p>
     *
     * @param conversationId 对话唯一标识
     * @return 对应的 File 实例
     */
    private File getConversationFile(String conversationId) {
        return new File(BASE_DIR, conversationId + ".kryo");
    }
}