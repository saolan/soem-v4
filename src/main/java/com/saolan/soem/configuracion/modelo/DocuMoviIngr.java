package com.saolan.soem.configuracion.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

/**
 * Documento de movimiento de ingreso (DOCU_MOVI_INGR): pagos, anticipos y
 * depositos a proveedores. Lo referencia {@code FORM_PAGO_MOVI_INGR}.
 */
@Entity
@Table(name = "docu_movi_ingr")
@PrimaryKeyJoinColumn(name = "documento_id")
@DiscriminatorValue("" + ModuloDocumento.CUENTAS_POR_PAGAR)
public class DocuMoviIngr extends Documento {

    private static final long serialVersionUID = 1L;

    /** PAGO-COBRO, ANTICIPO o DEPOSITO ({@code chk_docu_movi_ingr_tipo}, V18). */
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
        return ModuloDocumento.CUENTAS_POR_PAGAR;
    }
}
