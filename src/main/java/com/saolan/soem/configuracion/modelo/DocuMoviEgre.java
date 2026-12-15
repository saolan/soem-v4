package com.saolan.soem.configuracion.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

/**
 * Documento de movimiento de egreso (DOCU_MOVI_EGRE): cobros, anticipos y
 * depositos de clientes. Lo referencia {@code FORM_PAGO_MOVI_EGRE}.
 */
@Entity
@Table(name = "docu_movi_egre")
@PrimaryKeyJoinColumn(name = "documento_id")
@DiscriminatorValue("" + ModuloDocumento.CUENTAS_POR_COBRAR)
public class DocuMoviEgre extends Documento {

    private static final long serialVersionUID = 1L;

    /** PAGO-COBRO, ANTICIPO o DEPOSITO ({@code chk_docu_movi_egre_tipo}, V18). */
    @Column(name = "tipo", nullable = false, length = 12)
    private String tipo;

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo) {
        this.tipo = tipo;
    }

    @Override
    public Integer getModuloId() {
        return ModuloDocumento.CUENTAS_POR_COBRAR;
    }
}
