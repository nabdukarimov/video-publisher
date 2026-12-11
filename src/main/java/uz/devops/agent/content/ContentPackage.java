package uz.devops.agent.content;

import java.util.List;

/** LLM javobining JSON shakli. */
public record ContentPackage(
        String topic,
        String telegramPost,
        String videoCaption,
        String instagramCaption,
        List<Scene> scenes) {

    public ContentPackage {
        scenes = scenes == null ? List.of() : List.copyOf(scenes);
    }

    public ContentPackage withTopic(String newTopic) {
        return new ContentPackage(newTopic, telegramPost, videoCaption, instagramCaption, scenes);
    }
}
