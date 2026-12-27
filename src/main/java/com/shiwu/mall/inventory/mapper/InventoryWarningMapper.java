package com.shiwu.mall.inventory.mapper;

import com.shiwu.mall.inventory.dto.request.InventoryWarningRequest;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 维护按规格唯一的预警配置及并发版本
 */
@Mapper
public interface InventoryWarningMapper {

    /**
     * 在规格锁后读取配置版本
     */
    @Select("SELECT version FROM shiwu_inventory_warning WHERE sku_id=#{skuId}")
    Integer version(@Param("skuId") String skuId);

    /**
     * 新建预警配置，首次保存后版本为 1
     */
    @Insert("INSERT INTO shiwu_inventory_warning(id,sku_id,threshold,enabled,version,create_by,update_by) VALUES(#{id},#{input.skuId},#{input.threshold},#{input.enabled},1,#{operator},#{operator})")
    int insert(@Param("id") String id, @Param("input") InventoryWarningRequest input, @Param("operator") String operator);

    /**
     * 按版本更新预警配置
     */
    @Update("UPDATE shiwu_inventory_warning SET threshold=#{input.threshold},enabled=#{input.enabled},version=version+1,update_time=CURRENT_TIMESTAMP,update_by=#{operator} WHERE sku_id=#{input.skuId} AND version=#{input.version}")
    int update(@Param("input") InventoryWarningRequest input, @Param("operator") String operator);
}
