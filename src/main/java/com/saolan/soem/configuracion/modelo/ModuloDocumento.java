package com.saolan.soem.configuracion.modelo;

import java.util.Set;

/**
 * Identificadores de los parametros {@code Parametro-Modulos} (PARAMETRO
 * 6350-6355) que clasifican un {@link Documento}. Cada uno es el valor del
 * discriminador {@code documento.modulo_id} de una especializacion, por eso
 * los ids son fijos en el codigo: agregar un modulo exige una tabla y una
 * subclase nuevas. La descripcion y el estado (si admite documentos nuevos)
 * se leen de PARAMETRO.
 * <p>
 * Son {@code int} para usarlos en {@code switch} y, como expresion constante
 * {@code "" + CAJA}, en {@code @DiscriminatorValue}.
 */
public final class ModuloDocumento {

    /** {@link DocuCaja}. */
    public static final int CAJA = 6350;
    /** {@link DocuTran}. */
    public static final int CONTABILIDAD = 6351;
    /** {@link DocuEgre}. */
    public static final int EGRESO_VENTAS = 6352;
    /** {@link DocuIngr}. */
    public static final int INGRESO_COMPRAS = 6353;
    /** {@link DocuMoviEgre}. */
    public static final int CUENTAS_POR_COBRAR = 6354;
    /** {@link DocuMoviIngr}. */
    public static final int CUENTAS_POR_PAGAR = 6355;

    /** Todos los modulos con especializacion ({@code chk_documento_modulo_id}, V18). */
    public static final Set<Integer> TODOS = Set.of(CAJA, CONTABILIDAD, EGRESO_VENTAS, INGRESO_COMPRAS,
            CUENTAS_POR_COBRAR, CUENTAS_POR_PAGAR);

    private ModuloDocumento() {
    }
}
