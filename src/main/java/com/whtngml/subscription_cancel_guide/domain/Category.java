package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Category{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length =30)
    private String name;

    @Column(nullable = false,unique = true, length =30)
    private String slug;

    public Category(String name, String slug){
        this.name = name;
        this.slug = slug;
    }

    // 주소(slug)는 바꾸지 않고 이름만 고친다
    public void rename(String name){
        this.name = name;
    }

    public String iconName() {
        if (name == null) return "category";
        if (name.contains("OTT") || name.contains("영상")) return "smart_display";
        if (name.contains("음악") || name.contains("오디오")) return "music_note";
        if (name.contains("쇼핑")) return "shopping_bag";
        if (name.contains("배달") || name.contains("생활")) return "home";
        if (name.contains("도서") || name.contains("교육")) return "menu_book";
        if (name.contains("AI") || name.contains("업무")) return "auto_awesome";
        if (name.contains("클라우드") || name.contains("저장")) return "cloud";
        if (name.contains("게임")) return "sports_esports";
        return "category";
    }
}
