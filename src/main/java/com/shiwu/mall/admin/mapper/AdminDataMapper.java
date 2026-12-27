package com.shiwu.mall.admin.mapper;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.shiwu.mall.admin.dto.vo.AuditLogVO;
import com.shiwu.mall.admin.mapper.row.AdminAccountRow;
import com.shiwu.mall.admin.mapper.row.AdminMenuRow;
import com.shiwu.mall.admin.mapper.row.AdminPermissionLockRow;
import com.shiwu.mall.admin.mapper.row.AdminPermissionRow;
import com.shiwu.mall.admin.mapper.row.AdminRoleLockRow;
import com.shiwu.mall.admin.mapper.row.AdminRoleRow;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 统一处理后台模块的数据库访问
 */
@Mapper
public interface AdminDataMapper {

    /**
     * 查询管理员账号总数
     */
    @Select("SELECT COUNT(*) FROM shiwu_admin_user")
    long countAdmins();

    /**
     * 查询启用管理员账号总数
     */
    @Select("SELECT COUNT(*) FROM shiwu_admin_user WHERE status=1")
    long countEnabledAdmins();

    /**
     * 查询角色总数
     */
    @Select("SELECT COUNT(*) FROM shiwu_admin_role")
    long countRoles();

    /**
     * 分页查询管理员账号
     */
    @Select("SELECT id,username,display_name,status,create_time,update_time FROM shiwu_admin_user ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    @Results({ @Result(property = "id", column = "id"), @Result(property = "username", column = "username"),
            @Result(property = "displayName", column = "display_name"), @Result(property = "status", column = "status"),
            @Result(property = "createTime", column = "create_time"), @Result(property = "updateTime", column = "update_time") })
    List<AdminAccountRow> selectAdminPage(@Param("limit") int limit, @Param("offset") long offset);

    /**
     * 插入管理员账号
     */
    @Insert("INSERT INTO shiwu_admin_user(id,username,password_hash,display_name,status,auth_version,create_by,update_by) "
            + "VALUES(#{id},#{username},#{passwordHash},#{displayName},1,0,#{operatorId},#{operatorId})")
    int insertAdmin(@Param("id") long id, @Param("username") String username, @Param("passwordHash") String passwordHash,
            @Param("displayName") String displayName, @Param("operatorId") String operatorId);

    /**
     * 判断管理员账号是否存在
     */
    @Select("SELECT COUNT(*) FROM shiwu_admin_user WHERE id=#{userId}")
    long countAdminById(@Param("userId") long userId);

    /**
     * 查询账号用户名是否存在
     */
    @Select("SELECT COUNT(*) FROM shiwu_admin_user WHERE username=#{username}")
    long countAdminByUsername(@Param("username") String username);

    /**
     * 查询指定角色主键并加锁
     */
    @Select("SELECT id FROM shiwu_admin_role WHERE code=#{code} FOR UPDATE")
    Long selectRoleIdForUpdate(@Param("code") String code);

    /**
     * 查询启用角色
     */
    @Select("<script>SELECT id FROM shiwu_admin_role WHERE status=1 AND id IN "
            + "<foreach collection='roleIds' item='roleId' open='(' separator=',' close=')'>#{roleId}</foreach></script>")
    List<Long> selectEnabledRoleIds(@Param("roleIds") Collection<Long> roleIds);

    /**
     * 删除账号角色关系
     */
    @Delete("DELETE FROM shiwu_admin_user_role WHERE user_id=#{userId}")
    int deleteUserRoles(@Param("userId") long userId);

    /**
     * 插入账号角色关系
     */
    @Insert("INSERT INTO shiwu_admin_user_role(id,user_id,role_id,create_by,update_by) VALUES(#{id},#{userId},#{roleId},#{operatorId},#{operatorId})")
    int insertUserRole(@Param("id") long id, @Param("userId") long userId, @Param("roleId") long roleId,
            @Param("operatorId") String operatorId);

    /**
     * 递增管理员认证版本
     */
    @Update("UPDATE shiwu_admin_user SET auth_version=COALESCE(auth_version,0)+1,update_time=CURRENT_TIMESTAMP,update_by=#{operatorId} WHERE id=#{userId}")
    int incrementAdminAuthVersion(@Param("userId") long userId, @Param("operatorId") String operatorId);

    /**
     * 锁定并查询管理员状态
     */
    @Select("SELECT status FROM shiwu_admin_user WHERE id=#{userId} FOR UPDATE")
    List<Integer> selectAdminStatusForUpdate(@Param("userId") long userId);

    /**
     * 查询启用超级管理员账号
     */
    @Select("SELECT u.id FROM shiwu_admin_user u JOIN shiwu_admin_user_role ur ON ur.user_id=u.id "
            + "JOIN shiwu_admin_role r ON r.id=ur.role_id WHERE u.status=1 AND r.status=1 AND r.code='SUPER_ADMIN' FOR UPDATE")
    List<Long> selectEnabledSuperAdminIds();

    /**
     * 修改管理员状态
     */
    @Update("UPDATE shiwu_admin_user SET status=#{status},auth_version=COALESCE(auth_version,0)+1,update_time=CURRENT_TIMESTAMP,update_by=#{operatorId} WHERE id=#{userId}")
    int updateAdminStatus(@Param("userId") long userId, @Param("status") int status, @Param("operatorId") String operatorId);

    /**
     * 查询账号角色编码
     */
    @Select("SELECT r.code FROM shiwu_admin_role r JOIN shiwu_admin_user_role ur ON ur.role_id=r.id "
            + "WHERE ur.user_id=#{userId} AND r.status=1 ORDER BY r.sort_order")
    List<String> selectRoleCodes(@Param("userId") long userId);

    /**
     * 查询账号权限编码
     */
    @Select("SELECT DISTINCT p.code FROM shiwu_admin_permission p JOIN shiwu_admin_role_permission rp ON rp.permission_id=p.id "
            + "JOIN shiwu_admin_role r ON r.id=rp.role_id JOIN shiwu_admin_user_role ur ON ur.role_id=r.id "
            + "WHERE ur.user_id=#{userId} AND r.status=1 ORDER BY p.code")
    List<String> selectPermissionCodes(@Param("userId") long userId);

    /**
     * 查询菜单树节点
     */
    @Select("SELECT id,parent_id,name,module,route_name,route_path,permission_code,status "
            + "FROM shiwu_admin_menu ORDER BY sort_order,id")
    @Results({ @Result(property = "id", column = "id"), @Result(property = "parentId", column = "parent_id"),
            @Result(property = "name", column = "name"), @Result(property = "module", column = "module"), @Result(property = "routeName", column = "route_name"),
            @Result(property = "routePath", column = "route_path"), @Result(property = "permissionCode", column = "permission_code"),
            @Result(property = "status", column = "status") })
    List<AdminMenuRow> selectMenuNodes();

    /**
     * 查询角色列表
     */
    @Select("SELECT id,code,name,status,sort_order,built_in,create_time,update_time FROM shiwu_admin_role ORDER BY sort_order,id")
    @Results({ @Result(property = "id", column = "id"), @Result(property = "code", column = "code"),
            @Result(property = "name", column = "name"), @Result(property = "status", column = "status"),
            @Result(property = "sortOrder", column = "sort_order"), @Result(property = "builtIn", column = "built_in"),
            @Result(property = "createTime", column = "create_time"), @Result(property = "updateTime", column = "update_time") })
    List<AdminRoleRow> selectRoles();

    /**
     * 查询角色权限编码
     */
    @Select("SELECT p.code FROM shiwu_admin_permission p JOIN shiwu_admin_role_permission rp ON rp.permission_id=p.id "
            + "WHERE rp.role_id=#{roleId} ORDER BY p.code")
    List<String> selectRolePermissionCodes(@Param("roleId") long roleId);

    /**
     * 锁定超级管理员角色
     */
    @Select("SELECT id FROM shiwu_admin_role WHERE code='SUPER_ADMIN' FOR UPDATE")
    Long selectSuperAdminRoleIdForUpdate();

    /**
     * 查询角色关联账号
     */
    @Select("SELECT user_id FROM shiwu_admin_user_role WHERE role_id=#{roleId}")
    List<String> selectRoleUserIds(@Param("roleId") long roleId);

    /**
     * 删除角色权限关系
     */
    @Delete("DELETE FROM shiwu_admin_role_permission WHERE role_id=#{roleId} AND permission_id=#{permissionId}")
    int deleteRolePermission(@Param("roleId") long roleId, @Param("permissionId") long permissionId);

    /**
     * 查询权限列表
     */
    @Select("SELECT id,code,name,module,description,create_time,update_time FROM shiwu_admin_permission ORDER BY module,code")
    @Results({ @Result(property = "id", column = "id"), @Result(property = "code", column = "code"),
            @Result(property = "name", column = "name"), @Result(property = "module", column = "module"),
            @Result(property = "description", column = "description"),
            @Result(property = "createTime", column = "create_time"), @Result(property = "updateTime", column = "update_time") })
    List<AdminPermissionRow> selectPermissions();

    /**
     * 查询后台菜单列表
     */
    @Select("SELECT id,parent_id,name,module,route_name,route_path,permission_code,sort_order,status,create_time,update_time "
            + "FROM shiwu_admin_menu ORDER BY parent_id,sort_order,id")
    @Results({ @Result(property = "id", column = "id"), @Result(property = "parentId", column = "parent_id"),
            @Result(property = "name", column = "name"), @Result(property = "module", column = "module"), @Result(property = "routeName", column = "route_name"),
            @Result(property = "routePath", column = "route_path"), @Result(property = "permissionCode", column = "permission_code"),
            @Result(property = "sortOrder", column = "sort_order"), @Result(property = "status", column = "status"),
            @Result(property = "createTime", column = "create_time"), @Result(property = "updateTime", column = "update_time") })
    List<AdminMenuRow> selectAdminMenus();

    /**
     * 查询角色基本信息并锁定
     */
    @Select("SELECT code,status,built_in FROM shiwu_admin_role WHERE id=#{roleId} FOR UPDATE")
    @Results({ @Result(property = "code", column = "code"), @Result(property = "status", column = "status"),
            @Result(property = "builtIn", column = "built_in") })
    List<AdminRoleLockRow> selectRoleForUpdate(@Param("roleId") long roleId);

    /**
     * 查询启用超级管理员数量
     */
    @Select("SELECT COUNT(*) FROM shiwu_admin_user u JOIN shiwu_admin_user_role ur ON ur.user_id=u.id "
            + "JOIN shiwu_admin_role r ON r.id=ur.role_id WHERE r.code='SUPER_ADMIN' AND r.status=1 AND u.status=1")
    long countEnabledSuperAdmins();

    /**
     * 新增角色
     */
    @Insert("INSERT INTO shiwu_admin_role(id,code,name,status,built_in,sort_order,create_by,update_by) VALUES(#{id},#{code},#{name},#{status},0,#{sortOrder},#{operatorId},#{operatorId})")
    int insertRole(@Param("id") long id, @Param("code") String code, @Param("name") String name, @Param("status") int status,
            @Param("sortOrder") int sortOrder, @Param("operatorId") String operatorId);

    /**
     * 修改角色
     */
    @Update("UPDATE shiwu_admin_role SET code=#{code},name=#{name},status=#{status},sort_order=#{sortOrder},update_time=CURRENT_TIMESTAMP,update_by=#{operatorId} WHERE id=#{roleId}")
    int updateRole(@Param("roleId") long roleId, @Param("code") String code, @Param("name") String name, @Param("status") int status,
            @Param("sortOrder") int sortOrder, @Param("operatorId") String operatorId);

    /**
     * 修改角色启用状态
     */
    @Update("UPDATE shiwu_admin_role SET status=#{status},update_time=CURRENT_TIMESTAMP,update_by=#{operatorId} WHERE id=#{roleId}")
    int updateRoleStatus(@Param("roleId") long roleId, @Param("status") int status, @Param("operatorId") String operatorId);

    /**
     * 查询角色权限校验信息
     */
    @Select("SELECT code FROM shiwu_admin_role WHERE id=#{roleId} FOR UPDATE")
    List<String> selectRoleCodeForUpdate(@Param("roleId") long roleId);

    /**
     * 查询权限数量
     */
    @Select("<script>SELECT COUNT(*) FROM shiwu_admin_permission WHERE id IN "
            + "<foreach collection='permissionIds' item='permissionId' open='(' separator=',' close=')'>#{permissionId}</foreach></script>")
    long countPermissions(@Param("permissionIds") Collection<Long> permissionIds);

    /**
     * 删除角色全部权限
     */
    @Delete("DELETE FROM shiwu_admin_role_permission WHERE role_id=#{roleId}")
    int deleteRolePermissions(@Param("roleId") long roleId);

    /**
     * 新增角色权限
     */
    @Insert("INSERT INTO shiwu_admin_role_permission(id,role_id,permission_id,create_by,update_by) VALUES(#{id},#{roleId},#{permissionId},#{operatorId},#{operatorId})")
    int insertRolePermission(@Param("id") long id, @Param("roleId") long roleId, @Param("permissionId") long permissionId,
            @Param("operatorId") String operatorId);

    /**
     * 新增权限
     */
    @Insert("INSERT INTO shiwu_admin_permission(id,code,name,module,description,create_by,update_by) VALUES(#{id},#{code},#{name},#{module},#{description},#{operatorId},#{operatorId})")
    int insertPermission(@Param("id") long id, @Param("code") String code, @Param("name") String name, @Param("module") String module,
            @Param("description") String description, @Param("operatorId") String operatorId);

    /**
     * 查询权限并锁定
     */
    @Select("SELECT id,code FROM shiwu_admin_permission WHERE id=#{permissionId} FOR UPDATE")
    @Results({ @Result(property = "id", column = "id"), @Result(property = "code", column = "code") })
    List<AdminPermissionLockRow> selectPermissionForUpdate(@Param("permissionId") long permissionId);

    /**
     * 修改权限
     */
    @Update("UPDATE shiwu_admin_permission SET code=#{code},name=#{name},module=#{module},description=#{description},update_time=CURRENT_TIMESTAMP,update_by=#{operatorId} WHERE id=#{permissionId}")
    int updatePermission(@Param("permissionId") long permissionId, @Param("code") String code, @Param("name") String name,
            @Param("module") String module, @Param("description") String description, @Param("operatorId") String operatorId);

    /**
     * 判断菜单是否存在
     */
    @Select("SELECT COUNT(*) FROM shiwu_admin_menu WHERE id=#{menuId}")
    long countMenu(@Param("menuId") long menuId);

    /**
     * 判断权限编码是否存在
     */
    @Select("SELECT COUNT(*) FROM shiwu_admin_permission WHERE code=#{code}")
    long countPermissionCode(@Param("code") String code);

    /**
     * 新增菜单
     */
    @Insert("INSERT INTO shiwu_admin_menu(id,parent_id,name,module,route_name,route_path,permission_code,sort_order,status,create_by,update_by) "
            + "VALUES(#{id},#{parentId},#{name},#{module},#{routeName},#{routePath},#{permissionCode},#{sortOrder},#{status},#{operatorId},#{operatorId})")
    int insertMenu(@Param("id") long id, @Param("parentId") long parentId, @Param("name") String name, @Param("module") String module, @Param("routeName") String routeName,
            @Param("routePath") String routePath, @Param("permissionCode") String permissionCode, @Param("sortOrder") int sortOrder,
            @Param("status") int status, @Param("operatorId") String operatorId);

    /**
     * 修改菜单
     */
    @Update("UPDATE shiwu_admin_menu SET parent_id=#{parentId},name=#{name},module=#{module},route_name=#{routeName},route_path=#{routePath},permission_code=#{permissionCode},sort_order=#{sortOrder},status=#{status},update_time=CURRENT_TIMESTAMP,update_by=#{operatorId} WHERE id=#{menuId}")
    int updateMenu(@Param("menuId") long menuId, @Param("parentId") long parentId, @Param("name") String name, @Param("module") String module, @Param("routeName") String routeName,
            @Param("routePath") String routePath, @Param("permissionCode") String permissionCode, @Param("sortOrder") int sortOrder,
            @Param("status") int status, @Param("operatorId") String operatorId);

    /**
     * 修改菜单状态
     */
    @Update("UPDATE shiwu_admin_menu SET status=#{status},update_time=CURRENT_TIMESTAMP,update_by=#{operatorId} WHERE id=#{menuId}")
    int updateMenuStatus(@Param("menuId") long menuId, @Param("status") int status, @Param("operatorId") String operatorId);

    /**
     * 递增角色关联账号认证版本
     */
    @Update("UPDATE shiwu_admin_user SET auth_version=COALESCE(auth_version,0)+1,update_time=CURRENT_TIMESTAMP,update_by=#{operatorId} WHERE id=#{userId}")
    int incrementRoleUserAuthVersion(@Param("userId") String userId, @Param("operatorId") String operatorId);

    /**
     * 新增审计日志
     */
    @Insert("INSERT INTO shiwu_admin_audit_log(id,operator_id,operator_username,operator_role_codes,module,action,target_type,target_id,operation_summary,request_data,result_code,result_message,request_id,uri,client_ip,create_by,update_by) "
            + "VALUES(#{id},#{operatorId},#{operatorUsername},#{operatorRoleCodes},#{module},#{action},#{targetType},#{targetId},#{operationSummary},#{requestData},#{resultCode},#{resultMessage},#{requestId},#{uri},#{clientIp},#{operatorId},#{operatorId})")
    int insertAuditLog(@Param("id") long id, @Param("operatorId") String operatorId, @Param("operatorUsername") String operatorUsername,
            @Param("operatorRoleCodes") String operatorRoleCodes, @Param("module") String module, @Param("action") String action,
            @Param("targetType") String targetType, @Param("targetId") String targetId, @Param("operationSummary") String operationSummary,
            @Param("requestData") String requestData, @Param("resultCode") int resultCode, @Param("resultMessage") String resultMessage,
            @Param("requestId") String requestId, @Param("uri") String uri, @Param("clientIp") String clientIp);

    /**
     * 统计审计日志
     */
    @Select("<script>SELECT COUNT(*) FROM shiwu_admin_audit_log WHERE 1=1 "
            + "<if test=\"module != null and module != ''\">AND module=#{module}</if>"
             + "<if test=\"actions != null and actions.size() > 0\">AND action IN <foreach collection='actions' item='item' open='(' separator=',' close=')'>#{item}</foreach></if>"
            + "<if test=\"operatorUsername != null and operatorUsername != ''\">AND operator_username LIKE CONCAT('%',#{operatorUsername},'%')</if>"
            + "<if test=\"uri != null and uri != ''\">AND LOCATE(#{uri},uri)>0</if></script>")
    long countAuditLogs(@Param("module") String module, @Param("actions") Collection<String> actions,
            @Param("operatorUsername") String operatorUsername, @Param("uri") String uri);

    /**
     * 分页查询审计日志
     */
    @Select("<script>SELECT id AS id,operator_id AS operatorId,operator_username AS operatorUsername,operator_role_codes AS operatorRoleCodes,module,action,target_type AS targetType,target_id AS targetId,operation_summary AS operationSummary,request_data AS requestData,result_code AS resultCode,result_message AS resultMessage,request_id AS requestId,uri AS uri,client_ip AS clientIp,create_time AS createTime,update_time AS updateTime FROM shiwu_admin_audit_log WHERE 1=1 "
            + "<if test=\"module != null and module != ''\">AND module=#{module}</if>"
             + "<if test=\"actions != null and actions.size() > 0\">AND action IN <foreach collection='actions' item='item' open='(' separator=',' close=')'>#{item}</foreach></if>"
            + "<if test=\"operatorUsername != null and operatorUsername != ''\">AND operator_username LIKE CONCAT('%',#{operatorUsername},'%')</if>"
            + "<if test=\"uri != null and uri != ''\">AND LOCATE(#{uri},uri)>0</if>"
            + "ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<AuditLogVO> selectAuditLogs(@Param("module") String module, @Param("actions") Collection<String> actions,
            @Param("operatorUsername") String operatorUsername, @Param("uri") String uri,
            @Param("limit") int limit, @Param("offset") int offset);
}
