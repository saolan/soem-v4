package com.saolan.soem.configuracion.modelo;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

/**
 * Documento contable (DOCU_TRAN): diario, ingreso, egreso. Sin columnas
 * propias; su fila solo marca el tipo. Lo referencia {@code TRANSACCION}.
 */
@Entity
@Table(name = "docu_tran")
@PrimaryKeyJoinColumn(name = "documento_id")
@DiscriminatorValue("" + ModuloDocumento.CONTABILIDAD)
public class DocuTran extends Documento {

    private static final long serialVersionUID = 1L;

    @Override
    public Integer getModuloId() {
        return ModuloDocumento.CONTABILIDAD;
    }
}
