package com.cloudbrain.rbac.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "rbac_menu")
public class RbacMenu {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long parentId;

    @Column(nullable = false, length = 100)
    private String menuCode;

    @Column(nullable = false, length = 100)
    private String menuName;

    @Column(length = 255)
    private String path;

    @Column(length = 255)
    private String component;

    @Column(length = 100)
    private String icon;

    @Column(nullable = false, length = 32)
    private String appCode;

    @Column(nullable = false)
    private Integer sortOrder = 0;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected RbacMenu() {
    }

    public RbacMenu(Long parentId, String menuCode, String menuName, String path, String component,
                    String icon, String appCode, Integer sortOrder, Boolean enabled) {
        update(parentId, menuCode, menuName, path, component, icon, appCode, sortOrder, enabled);
    }

    public void update(Long parentId, String menuCode, String menuName, String path, String component,
                       String icon, String appCode, Integer sortOrder, Boolean enabled) {
        this.parentId = parentId;
        this.menuCode = menuCode;
        this.menuName = menuName;
        this.path = path;
        this.component = component;
        this.icon = icon;
        this.appCode = appCode;
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
        this.enabled = enabled == null || enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getParentId() {
        return parentId;
    }

    public String getMenuCode() {
        return menuCode;
    }

    public String getMenuName() {
        return menuName;
    }

    public String getPath() {
        return path;
    }

    public String getComponent() {
        return component;
    }

    public String getIcon() {
        return icon;
    }

    public String getAppCode() {
        return appCode;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
