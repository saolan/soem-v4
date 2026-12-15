package com.saolan.soem.configuracion.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

/**
 * Documento de caja (DOCU_CAJA): apertura, egreso y cierre de sesion. Lo
 * referencia {@code CAJA_MOVI}.
 */
@Entity
@Table(name = "docu_caja")
@PrimaryKeyJoinColumn(name = "documento_id")
@DiscriminatorValue("" + ModuloDocumento.CAJA)
public class DocuCaja extends Documento {

    private static final long serialVersionUID = 1L;

    @Column(name = "abre_caja", nullable = false)
    private Boolean abreCaja;

    public Boolean getAbreCaja() {
        return abreCaja;
    }

    public void setAbreCaja(Boolean abreCaja) {
        this.abreCaja = abreCaja;
    }

    @Override
    public Integer getModuloId() {
        return ModuloDocumento.CAJA;
    }
}
